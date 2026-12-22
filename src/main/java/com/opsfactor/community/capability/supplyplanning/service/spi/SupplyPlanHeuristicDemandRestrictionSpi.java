package com.opsfactor.community.capability.supplyplanning.service.spi;

import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.engine.constrained.CorteProporcional;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.ConsideredDirectDemandItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.platform.utility.Constantes.TipoPlano;

import java.util.List;

/** Integra fontes opcionais de consumo ao saldo e à restrição do heurístico. */
public interface SupplyPlanHeuristicDemandRestrictionSpi {

    /** Consumo no período que ainda não está representado no saldo comum. */
    double getConsumoAdicional(
            SupplyPlanningProjection projection, int periodo, Material material,
            TipoPlano tipoPlano, UnitOfMeasure unidade);

    /** Parcelas restritas elegíveis após o corte do plano de demanda. */
    List<CorteProporcional.Parcela> getParcelasDemandaAdicional(
            SupplyPlanningProjection projection, int periodo, Material material,
            UnitOfMeasure unidade);

    /** Last resort during an inventory shortage: quantities already in picking. */
    default List<CorteProporcional.Parcela> getParcelasRemessasEmSeparacao(
            SupplyPlanningProjection projection, int periodo, Material material, UnitOfMeasure unidade) {

        return List.of();

    }

    /** Permite que a extensão acompanhe o corte físico do plano de demanda. */
    default void aplicaCorteValoresPlanoDemanda(ConsideredDirectDemandItem linha, double fracaoCortada) {
    }

}
