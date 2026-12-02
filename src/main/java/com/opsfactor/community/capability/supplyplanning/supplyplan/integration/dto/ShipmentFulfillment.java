package com.opsfactor.community.capability.supplyplanning.supplyplan.integration.dto;

/** Deriva a falta sem criar detalhe para fotografias históricas. */
public final class ShipmentFulfillment {

    private ShipmentFulfillment() {
    }

    public static Double unfulfilled(Double requested, Double fulfilled) {

        return requested == null || fulfilled == null ? null : Math.max(0.0, requested - fulfilled);

    }

}
