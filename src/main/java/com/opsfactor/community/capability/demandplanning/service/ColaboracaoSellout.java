package com.opsfactor.community.capability.demandplanning.service;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanningExecutionProfile;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlan;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlanItem;
import com.opsfactor.community.capability.supplyplanning.service.SelloutSupplyService;
import com.opsfactor.community.capability.supplyplanning.service.SelloutSupplyService.Consumo;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Acumulador exclusivo da rodada. O segundo forecast só existe no cluster que o
 * calcula. A única informação retida para a malha é o consumo das folhas com estoque.
 */
final class ColaboracaoSellout {

    private final Map<String, Boolean> participantes;
    private final boolean projetarEstoque;
    private final Map<DemandPlanItem, Consumo> pendentes = new ConcurrentHashMap<>();

    ColaboracaoSellout(DemandPlanningExecutionProfile perfil) {

        boolean ativa = Boolean.TRUE.equals(perfil.getExecutarPlanejamentoColaborativo())
                && Boolean.TRUE.equals(perfil.getGerarColaboracaoSellout());
        participantes = ativa ? Map.copyOf(perfil.getLocationsColaboracaoSellout()) : Map.of();
        projetarEstoque = ativa && Boolean.TRUE.equals(perfil.getProjetarSellinComEstoque());
        if (ativa && participantes.isEmpty()) {
            throw new IllegalArgumentException("Select at least one customer for sell-out collaboration.");
        }

    }

    /** Restringe a substituição do histórico e a escrita final ao mesmo conjunto. */
    Set<String> clientes() {

        return participantes.keySet();

    }

    /**
     * A igualdade das linhas é a chave do plano, local, material e período. Uma folha
     * que só existe no sell-out entra com baseline zero. Ausência de histórico no
     * cenário alternativo não significa consumo zero e não pode apagar uma venda.
     */
    void conciliar(List<DemandPlanItem> originais, List<DemandPlanItem> alternativas, GlobalParameters parametros) {

        Map<DemandPlanItem, DemandPlanItem> porChave = new HashMap<>();
        for (DemandPlanItem linha : originais) {
            if (participantes.containsKey(linha.getLocation().getId())) {
                porChave.put(linha, linha);
            }
        }

        for (DemandPlanItem alternativa : alternativas) {
            String cliente = alternativa.getLocation().getId();
            if (!participantes.containsKey(cliente)) continue;
            double consumo = alternativa.getQuantidadeBaseline();
            if (!Double.isFinite(consumo) || consumo < 0) {
                throw new IllegalStateException("Invalid sell-out forecast for " + cliente + " / " + alternativa.getProduto().getId());
            }
            DemandPlanItem original = porChave.remove(alternativa);
            if (original == null) {
                // Não transferir componentes, tendência ou sazonalidade do cenário paralelo.
                original = new DemandPlanItem(alternativa.getKey());
                original.setUnidadeMedida(alternativa.getUnidadeMedida(parametros));
                original.setQuantidadeBaseline(0.0);
                originais.add(original);
            }
            if (!original.getUnidadeMedida(parametros).equals(alternativa.getUnidadeMedida(parametros))) {
                throw new IllegalStateException("Incompatible sell-out unit for " + cliente);
            }
            if (projetarEstoque && participantes.get(cliente)) {
                Consumo entrada = new Consumo(original.getLocation(), original.getProduto(),
                        original.getDataReferencia(), original.getUnidadeMedida(parametros), consumo);
                if (pendentes.putIfAbsent(original, entrada) != null) {
                    throw new IllegalStateException("Duplicate sell-out consumption for " + entrada);
                }
            } else {
                original.setQuantidadeAjusteSellout(consumo - original.getQuantidadeBaseline());
            }
        }

        if (!porChave.isEmpty()) {
            DemandPlanItem linha = porChave.values().iterator().next();
            throw new IllegalStateException("Missing sell-out forecast for " + linha.getLocation().getId()
                    + " / " + linha.getProduto().getId() + " / " + linha.getDataReferencia());
        }

    }

    /** Folhas com estoque são persistidas após a projeção conjunta, sem insert seguido de update. */
    boolean aguardaReposicao(DemandPlanItem linha) {

        return pendentes.containsKey(linha);

    }

    /** Uma única execução para todos os clusters, antes do pós-processamento do plano. */
    List<DemandPlanItem> projetar(DemandPlan plano, SelloutSupplyService supply) {

        if (pendentes.isEmpty()) return List.of();
        Map<Consumo, Double> reposicoes = supply.projetar(plano, List.copyOf(pendentes.values()));
        pendentes.forEach((linha, consumo) -> {
            Double reposicao = reposicoes.get(consumo);
            if (reposicao == null || !Double.isFinite(reposicao) || reposicao < 0) {
                throw new IllegalStateException("Missing or invalid replenishment for " + consumo);
            }
            linha.setQuantidadeAjusteSellout(reposicao - linha.getQuantidadeBaseline());
        });
        return List.copyOf(pendentes.keySet());

    }

}
