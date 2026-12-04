package com.opsfactor.community.capability.supplyplanning.supplyplan.service;

import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnidadeMedida;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.supplyplanning.engine.SupplyPlanning;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanLinha;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.platform.utility.Constantes.TipoPlano;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Preserves the original shipment booking when a user edits a planned movement. */
final class EstoqueLivreNaEdicaoDoPlano {

    private EstoqueLivreNaEdicaoDoPlano() {}

    private record Periodo(int posicao, double movimentoAnterior, double livreAnterior) {}
    record Serie(UnidadeMedida unidade, List<Periodo> periodos) {}

    static Map<Produto, Serie> captura(SupplyPlanningProjection projection, TipoPlano tipoPlano) {
        if (!Boolean.TRUE.equals(projection.getSupplyPlan().getOrderLineSnapshotAvailable())) {
            return Map.of();
        }
        var calendario = projection.getCalendario();
        int primeiro = calendario.getPosicaoPeriodoPresente();
        Map<Produto, Serie> saldos = new LinkedHashMap<>();
        for (Produto material : projection.getMaterialProjection().getMateriaisAtivos()) {
            Double reserva = projection.getInventoryPlanLinha(primeiro - 1, material)
                    .map(InventoryPlanLinha::getQuantidadeEstoqueEmpenhado).orElse(null);
            if (reserva == null || reserva == 0.0) {
                continue;
            }
            UnidadeMedida unidade = projection.getCadastroEParametrosProjection()
                    .getSNPUnidadeMedidaPadrao(material, projection.getLocation());
            List<Periodo> periodos = new ArrayList<>();
            for (int periodo = primeiro; periodo <= calendario.getPosicaoPeriodoFinalFuturo(); periodo++) {
                periodos.add(new Periodo(periodo,
                        SupplyPlanning.getSaldoEntradasSaidas(projection, periodo, material, tipoPlano, unidade, true, true),
                        projection.getQuantidadeEstoqueProjetado(periodo, material, tipoPlano, unidade)));
            }
            saldos.put(material, new Serie(unidade, periodos));
        }
        return saldos;
    }

    static void atualiza(SupplyPlanningProjection projection, TipoPlano tipoPlano, Map<Produto, Serie> antes) {
        var materiaisSemReserva = new HashSet<>(projection.getMaterialProjection().getMateriaisAtivos());
        materiaisSemReserva.removeAll(antes.keySet());
        SupplyPlanning.atualizaEstoqueProjetadoSemLimitarAZero(projection, materiaisSemReserva, tipoPlano);
        if (!projection.getPerfilExecucaoSupplyPlanConsiderado().getPermiteBacklogDemanda()) {
            for (InventoryPlanLinha linha : projection.getTodosInventoryPlanLinhas()) {
                if (!antes.containsKey(linha.getProduto())) {
                    SupplyPlanning.limitaEstoqueNegativoAZero(tipoPlano, linha);
                }
            }
        }
        antes.forEach((material, serie) -> {
            double deltaAcumulado = 0;
            for (Periodo periodo : serie.periodos()) {
                double novoMovimento = SupplyPlanning.getSaldoEntradasSaidas(
                        projection, periodo.posicao(), material, tipoPlano, serie.unidade(), true, true);
                deltaAcumulado += novoMovimento - periodo.movimentoAnterior();
                projection.setQuantidadeEstoqueProjetado(periodo.posicao(), material,
                        periodo.livreAnterior() + deltaAcumulado, serie.unidade(), tipoPlano);
            }
        });
    }
}
