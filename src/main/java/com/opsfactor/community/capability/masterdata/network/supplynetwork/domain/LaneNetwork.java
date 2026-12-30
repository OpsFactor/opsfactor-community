package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import java.io.Serializable;
import java.util.List;

/** Public contract for directed lanes and their availability by network version. */
public final class LaneNetwork {

    private LaneNetwork() {}

    /**
     * Some application mappers ignore unknown JSON fields. Reject those fields
     * even for nested rows, so a successful response always covers the full patch.
     */
    public interface StrictRow {

        @JsonAnySetter
        default void rejectField(String field, Object value) {

            throw new IllegalArgumentException("Unsupported transportation lane field: " + field);

        }

    }

    public record Lane(String originId, String destinationId, Boolean active, Double leadTimeDays)
            implements Serializable, StrictRow {}

    public record NetworkPolicy(String versionId, Boolean includeUnspecified) implements Serializable, StrictRow {}

    public record LanePolicy(String versionId, String originId, String destinationId, Boolean active)
            implements Serializable, StrictRow {}

    public record Config(List<Lane> lanes, List<NetworkPolicy> versions, List<LanePolicy> overrides) implements StrictRow {}

    public record Option(String id, String description) {}
    public record Options(List<Option> locations, List<Option> versions) {}

}
