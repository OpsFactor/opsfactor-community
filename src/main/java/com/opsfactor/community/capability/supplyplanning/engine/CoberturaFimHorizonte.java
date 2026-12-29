package com.opsfactor.community.capability.supplyplanning.engine;

import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes;

import java.util.function.IntToDoubleFunction;

/**
 * Referência de fechamento de um único material e local. A série é calculada uma
 * vez por atualização e compartilhada pelas coberturas de segurança e máxima.
 * Não cria movimentos ou períodos fora do calendário do plano.
 */
public final class CoberturaFimHorizonte {

    private final int presente;
    private final double[] diasDisponiveis;
    private final double mediaDiaria;

    /** Conta dias corridos, inclusive os períodos sem demanda e as semanas parciais. */
    CoberturaFimHorizonte(Calendario calendario, IntToDoubleFunction demandaPorPeriodo) {

        presente = calendario.getPosicaoPeriodoPresente();
        int fim = calendario.getPosicaoPeriodoFinalFuturo();
        if (fim < presente) {
            throw new IllegalArgumentException("Safety stock requires a nonempty planning horizon.");
        }
        diasDisponiveis = new double[fim - presente + 2];
        double total = 0;
        for (int periodo = fim; periodo >= presente; periodo--) {
            double dias = calendario.getNumeroDiasNoPeriodo(periodo);
            double demanda = demandaPorPeriodo.applyAsDouble(periodo);
            if (!(dias > 0) || !Double.isFinite(dias) || !Double.isFinite(demanda)) {
                throw new IllegalStateException("Invalid calendar or Demand Plan for safety stock at period " + periodo);
            }
            int indice = periodo - presente;
            diasDisponiveis[indice] = dias + diasDisponiveis[indice + 1];
            total += Math.max(0, demanda);
        }
        mediaDiaria = total / diasDisponiveis[0];

    }

    /** A cobertura de um estoque de fechamento começa no período seguinte. */
    public double complemento(int fechamento, double coberturaDias) {

        return Math.max(0, coberturaDias - diasApos(fechamento)) * mediaDiaria;

    }

    double diasApos(int fechamento) {

        return diasDisponiveis[fechamento - presente + 1];

    }

    /**
     * Os destinos e os produtos finais são planejados antes de suas origens e insumos.
     * Essa primeira estimativa das saídas já incorpora a malha, os lotes e os prazos.
     * Calcula a média antes da reposição local, sem realimentá-la com a própria meta.
     */
    public static CoberturaFimHorizonte calcular(
            SupplyPlanningProjection projection, Material material, UnitOfMeasure unidade,
            Constantes.TipoPlano tipoPlano) {

        return new CoberturaFimHorizonte(projection.getCalendario(), periodo ->
                SupplyPlanning.consumoParaCobertura(projection, periodo, material, tipoPlano, unidade));

    }
}
