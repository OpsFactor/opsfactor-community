package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.jackson.annotation.JsonCreator;

/** Physical mode of a leg or the main service offered on a lane. */
public enum ModalTransporte {
    RODOVIARIO("Road"),
    FERROVIARIO("Rail"),
    MARITIMO("Maritime"),
    FLUVIAL("River"),
    AEREO("Air"),
    DUTOVIARIO("Pipeline");

    private final String label;

    ModalTransporte(String label) {

        this.label = label;

    }

    /** Stable spelling shared by the spreadsheet, REST and MCP. */
    @JsonValue
    public String label() {

        return label;

    }

    /** Empty and unknown modes cannot select a vehicle implicitly. */
    @JsonCreator
    public static ModalTransporte fromLabel(String label) {

        for (ModalTransporte mode : values()) {
            if (label != null && mode.label.equalsIgnoreCase(label.strip())) {
                return mode;
            }
        }
        throw new IllegalArgumentException("Invalid transport mode '" + label
                + "'. Expected Road, Rail, Maritime, River, Air or Pipeline.");

    }
}
