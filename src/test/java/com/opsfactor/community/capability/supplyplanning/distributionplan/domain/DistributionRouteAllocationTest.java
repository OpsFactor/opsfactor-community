package com.opsfactor.community.capability.supplyplanning.distributionplan.domain;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.ModalTransporte;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** Duas rotas podem atender a mesma janela sem duplicar a linha do plano. */
class DistributionRouteAllocationTest {

    private static DistributionPlanItem item() {

        SupplyPlan plan = new SupplyPlan();
        plan.setId(101L);
        LocalDateTime shipment = LocalDateTime.of(2026, 1, 1, 23, 59, 59);
        return new DistributionPlanItem(new DistributionPlanItem.DistributionPlanItemKey(plan, new Location("D"), new Location("O"),
                new Material("M"), shipment, shipment.plusDays(1)));

    }

    @Test
    void combinesOnlyUsedRoutesAcrossSolverPasses() {

        DistributionPlanItem item = item();
        assertTrue(item.checkedRouteAllocations().isEmpty());
        item.allocateRoute(1, ModalTransporte.RODOVIARIO, "EA", 2.0, 10, false, true);
        item.allocateRoute(2, ModalTransporte.AEREO, "EA", 5.0, 3, false, true);
        item.allocateRoute(3, ModalTransporte.FLUVIAL, "EA", null, 0, false, true);
        item.publishRouteTotals(false, true);
        item.allocateRoute(2, ModalTransporte.AEREO, "EA", 5.0, 19, true, false);
        item.publishRouteTotals(true, false);
        assertEquals(13, item.getQuantidadeOrdemPlanejadaRestrita());
        assertEquals(19, item.getQuantidadeOrdemPlanejadaIrrestrita());
        assertEquals(2, item.checkedRouteAllocations().size());
        var flight = item.checkedRouteAllocations().stream()
                .filter(a -> a.getKey().getRouteNumber() == 2).findFirst().orElseThrow();
        assertEquals(101L, flight.getKey().getSupplyPlanId());
        assertEquals("O", flight.getKey().getOriginId());
        assertEquals("D", flight.getKey().getDestinationId());
        assertEquals("M", flight.getKey().getMaterialId());
        assertEquals(item.getDataExpedicao(), flight.getKey().getShippedAt());
        assertEquals(item.getDataRecebimento(), flight.getKey().getReceivedAt());
        assertEquals(3, flight.getConstrainedQuantity());
        assertEquals(19, flight.getUnconstrainedQuantity());
        assertEquals(5.0, flight.getUnitCost());
        assertEquals("EA", flight.getUomId());

    }

    @Test
    void protectsTheSnapshotFromUnallocatedRoundingAndClearsOnRerun() {

        DistributionPlanItem item = item();
        item.allocateRoute(1, ModalTransporte.RODOVIARIO, "EA", 0.0, 0.0000001, true, true);
        item.publishRouteTotals(true, true);
        assertEquals(1, item.checkedRouteAllocations().size());
        item.setQuantidadeOrdemPlanejadaRestrita(1.0);
        assertThrows(IllegalStateException.class, item::checkedRouteAllocations);
        item.resetRouteAllocations();
        assertFalse(item.hasRouteAllocations());
        assertTrue(item.checkedRouteAllocations().isEmpty());

    }
}
