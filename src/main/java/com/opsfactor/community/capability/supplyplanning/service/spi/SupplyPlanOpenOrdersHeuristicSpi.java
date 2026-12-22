package com.opsfactor.community.capability.supplyplanning.service.spi;

import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.LocationProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.MaterialProjection;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjection;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;

/**
 * Extensão opcional para acrescentar ao heurístico as ordens abertas mantidas
 * exclusivamente pelo Enterprise.
 *
 * <p>O Community não conhece entidades nem repositories de pedidos. Quando a
 * implementação não está presente, o plano heurístico mantém somente as
 * entradas abertas da edição Community. O Enterprise usa o mesmo calendário,
 * filtros e projections comuns para representar transferências e compras como
 * movimentos firmes, e vendas como demanda direta considerada.</p>
 */
public interface SupplyPlanOpenOrdersHeuristicSpi {

    /**
     * Materializa as entradas firmes e a carteira de vendas de um novo plano
     * antes de o motor heurístico iniciar a alocação.
     */
    void materializaEntradasECarteiraParaNovoPlanoHeuristico(
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            SupplyNetworkProjection supplyNetworkProjection,
            PoliticaEstoquesProjection politicaEstoquesProjection,
            MaterialProjection materialProjection,
            LocationProjection locationProjection);

    /**
     * Prepares open-order inputs and returns the publication step for the solved heuristic result.
     * The default does not maintain edition-specific shipment provenance.
     */
    default Runnable preparaEntradasComPublicacaoDeRemessas(
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            SupplyNetworkProjection supplyNetworkProjection,
            PoliticaEstoquesProjection politicaEstoquesProjection,
            MaterialProjection materialProjection,
            LocationProjection locationProjection) {

        materializaEntradasECarteiraParaNovoPlanoHeuristico(supplyPlan, perfilExecucaoSupplyPlan,
                supplyNetworkProjection, politicaEstoquesProjection, materialProjection, locationProjection);
        return () -> {};
    }

    /** Verifica se os resultados comerciais de um plano permitem reexecução heurística. */
    default void validaReexecucaoHeuristica(SupplyPlan supplyPlan) {

    }

    /** Retira a disponibilidade de saídas físicas sem dados atuais no resultado recalculado. */
    default void invalidaProvenienciaRemessasDepoisDoRecalculo(SupplyPlan supplyPlan) {

    }

    /**
     * Recompõe somente a carteira de vendas quando uma reexecução não possui
     * mais sua fotografia persistida de demanda direta.
     */
    void materializaCarteiraParaDemandaDiretaHeuristica(
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            SupplyNetworkProjection supplyNetworkProjection,
            PoliticaEstoquesProjection politicaEstoquesProjection,
            MaterialProjection materialProjection,
            LocationProjection locationProjection);

}
