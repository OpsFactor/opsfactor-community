package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneNetwork.*;
import java.io.Serializable;
import java.util.*;

/** One immutable lookup per projection. A stored version binding still takes precedence over the default. */
public class LaneIndex {

    public record Pair(String origin, String destination) implements Serializable {}
    public record Scope(String version, Pair lane) {}

    protected final Map<Pair, Lane> lanes = new LinkedHashMap<>();
    private final Map<Scope, Boolean> overrides = new HashMap<>();
    private final Map<String, Boolean> defaults = new HashMap<>();

    /** The projection consumes only the effective lane's settings. */
    public interface Settings extends Serializable {

        boolean active();
        Double leadTime(Double registered);

        default boolean permits(String material, boolean registered, boolean original) {

            return active() && original;

        }

        default boolean hasMaterialPolicy() {

            return false;

        }

    }

    private record Availability(boolean active, Double days) implements Settings {

        public Double leadTime(Double registered) {

            return registered != null ? registered : days;

        }

    }

    /** Keys are validated before indexing. Never silently replace a duplicate input. */
    public static void require(boolean valid, String detail) {

        if (!valid) throw new IllegalArgumentException(detail);

    }

    protected static void amount(Double value, String field) {

        require(value == null || Double.isFinite(value) && value >= 0, field + " must be finite and non-negative.");

    }

    protected Pair lane(String origin, String destination) {

        Pair key = new Pair(origin, destination);
        require(lanes.containsKey(key), "Unknown transportation lane " + key);
        return key;

    }

    public LaneIndex(Config config) {

        for (Lane row : config.lanes()) {
            Pair pair = new Pair(row.originId(), row.destinationId());
            require(!pair.origin.equals(pair.destination), "Identical lane endpoints " + pair);
            require(row.active() != null, "Missing active flag " + pair);
            amount(row.leadTimeDays(), "Lane lead time");
            require(lanes.putIfAbsent(pair, row) == null, "Duplicate lane " + pair);
        }
        for (NetworkPolicy row : config.versions()) {
            require(row.includeUnspecified() != null, "Missing includeUnspecified on " + row.versionId());
            defaults.put(row.versionId(), row.includeUnspecified());
        }
        for (LanePolicy row : config.overrides()) {
            Pair pair = lane(row.originId(), row.destinationId());
            require(row.active() != null, "Missing lane activation " + pair);
            overrides.put(new Scope(row.versionId(), pair), row.active());
        }

    }

    public Set<Pair> pairs() {

        return Collections.unmodifiableSet(lanes.keySet());

    }

    /** Existing bindings stay visible when disabled, so their historical parameters remain addressable. */
    public boolean included(String version, Pair pair, boolean existing) {

        return existing || overrides.getOrDefault(new Scope(version, pair), defaults.getOrDefault(version, false));

    }

    protected boolean active(String version, Pair pair, Boolean existing) {

        Boolean override = overrides.get(new Scope(version, pair));
        if (override != null) return override;
        if (existing != null) return existing;
        return defaults.getOrDefault(version, false) && lanes.get(pair).active();

    }

    public Settings resolve(String version, Pair pair, Boolean existing) {

        return new Availability(active(version, pair, existing), lanes.get(pair).leadTimeDays());

    }

}
