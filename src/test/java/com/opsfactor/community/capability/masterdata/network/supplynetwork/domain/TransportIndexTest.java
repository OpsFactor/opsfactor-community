package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportNetwork.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportIndex.Pair;
import org.junit.jupiter.api.Test;
import java.util.List;
import static com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.ModalTransporte.*;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic routes share a terminal and include a mode-specific price. */
class TransportIndexTest {

    private static final Pair PAIR = new Pair("A", "B");

    private Config graph(Double lastLeg, Double wholeTrip, String transfer, boolean disable) {

        return new Config(List.of(new Lane("A", "B", true, 8.0)),
                List.of(new Leg("first", "A", "P", RODOVIARIO, 1.0, null, 25.0),
                        new Leg("second", transfer, "B", MARITIMO, 4.0, null, lastLeg)),
                List.of(new LaneRoute("A", "B", 10, MARITIMO, true, null, wholeTrip, 50.0, 10.0),
                        new LaneRoute("A", "B", 20, AEREO, true, 1.0, 500.0, 20.0, 10.0)),
                List.of(new RouteStep("A", "B", 10, 20, "second", 0.5),
                        new RouteStep("A", "B", 10, 10, "first", null)),
                List.of(new VehicleCost("second", "SHIP", 80.0)),
                List.of(new NetworkPolicy("open", true)),
                List.of(new LanePolicy("v", "A", "B", true, MaterialPolicy.LANE)),
                List.of(new RouteSwitch("v", "A", "B", 20, !disable)),
                List.of(new LaneMaterial("A", "B", "M")), List.of(new LaneFleet("A", "B", "F")));

    }

    @Test
    void usesCompleteLegsAndSpecificVehicleWithoutChangingDuration() {

        var index = new TransportIndex(graph(100.0, 300.0, "P", false));
        var plan = index.resolve("v", PAIR, null);
        assertEquals(2, plan.routes().size());
        assertEquals(5.5, plan.routes().getFirst().leadTimeDays());
        assertEquals(125.0, plan.routes().getFirst().tripCost());
        assertEquals(105.0, plan.byVehicle().get(10).get("SHIP").tripCost());
        assertEquals(500.0, plan.routes().getLast().tripCost());
        assertEquals(1.0, plan.routes().getLast().leadTimeDays());
        assertTrue(plan.permits("M", false, false));
        assertFalse(plan.permits("X", true, true));
        assertTrue(plan.fleets().contains("F"));
        assertFalse(index.resolve("closed", PAIR, null).active());
        assertTrue(index.resolve("open", PAIR, null).active());

    }

    @Test
    void partialSumRequiresFullRouteAndFreeTravelIsDifferentFromMissingPrice() {

        var fallback = new TransportIndex(graph(null, 0.0, "P", true)).resolve("v", PAIR, null);
        assertEquals(1, fallback.routes().size());
        assertEquals(0.0, fallback.standard().tripCost());
        assertEquals("ROUTE", fallback.standard().costSource());
        assertTrue(fallback.standard().warning().contains("1/2"));
        var incomplete = new TransportIndex(graph(null, null, "P", true)).resolve("v", PAIR, null);
        assertNull(incomplete.standard().tripCost());
        assertEquals("INCOMPLETE", incomplete.standard().costSource());

    }

    @Test
    void previewRespectsOldVersionBindingsAndDisabledRoutes() {

        var network = new TransportIndex(graph(10.0, 1.0, "P", true));
        Selection route = new Selection("closed", "A", "B", 10, null);
        assertTrue(network.preview(route, true).active());
        assertFalse(network.preview(route, false).active());
        assertFalse(network.preview(new Selection("v", "A", "B", 20, null), true).active());

    }

    @Test
    void rejectsDisconnectedRoutesAndInvalidAmounts() {

        assertThrows(IllegalArgumentException.class, () -> new TransportIndex(graph(40.0, 1.0, "Q", false)));
        assertThrows(IllegalArgumentException.class, () -> new TransportIndex(graph(Double.NaN, 1.0, "P", false)));
        assertThrows(IllegalArgumentException.class, () -> new TransportIndex(graph(1.0, -1.0, "P", false)));

    }

    @Test
    void globalLaneWorksWithoutRoutesAndVersionPolicyUsesExplicitMaterialRecords() {

        Config config = new Config(List.of(new Lane("A", "B", true, 2.0)), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(
                new LanePolicy("v", "A", "B", true, MaterialPolicy.VERSION),
                new LanePolicy("all", "A", "B", true, MaterialPolicy.ALL)), List.of(), List.of(), List.of());
        var index = new TransportIndex(config);
        var version = index.resolve("v", PAIR, null);
        assertTrue(version.routes().isEmpty());
        assertEquals(2.0, version.standard().leadTimeDays());
        assertFalse(version.permits("M", false, true));
        assertTrue(version.permits("M", true, false));
        assertTrue(index.resolve("all", PAIR, null).permits("M", false, false));

    }

}
