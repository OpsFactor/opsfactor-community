package com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.facade.spi;

import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.demandplanning.demandplan.projection.DemandPlanningProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.platform.calendar.Calendario;

/**
 * Read-only snapshots shared with installed edition diagnostic contributors.
 * The selected profile owns the planning calendar; extensions retain the same
 * material, location, network and demand scope as the quantitative diagnostic.
 */
public record SupplyConversionDiagnosticContext(
        SupplyNetworkVersion networkVersion,
        SupplyPlanExecutionProfile executionProfile,
        Calendario calendar,
        DemandPlanningProjection demand,
        SupplyNetworkProjection network,
        CadastroEParametrosProjection parameters,
        UnidadeMedidaProjection units) {

}
