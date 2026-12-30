package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import java.io.Serializable;
import java.util.List;

/**
 * Public register of physical lanes. Network-specific settings reference the
 * directed pair and never form part of a route or a reusable leg's identity.
 * Null collections mean no edits. Costs are per trip in company currency.
 */
public final class TransportNetwork {

    private TransportNetwork() {}

    public enum MaterialPolicy { ALL, LANE, VERSION }

    public record Lane(String originId, String destinationId, Boolean active, Double leadTimeDays) implements Serializable {}

    public record Leg(String legId, String originId, String destinationId, ModalTransporte mode, Double transitDays, Double distanceKm, Double tripCost) implements Serializable {}

    public record LaneRoute(String originId, String destinationId, Integer alternativeNumber, ModalTransporte primaryMode, Boolean active, Double leadTimeDays, Double tripCost, Double capacityPerPeriod, Double tripCapacity) implements Serializable {}

    public record RouteStep(String originId, String destinationId, Integer alternativeNumber, Integer sequence, String legId, Double transferDays) implements Serializable {}

    public record VehicleCost(String legId, String vehicleTypeId, Double tripCost) implements Serializable {}

    public record NetworkPolicy(String versionId, Boolean includeUnspecified) implements Serializable {}

    public record LanePolicy(String versionId, String originId, String destinationId, Boolean active, MaterialPolicy materialPolicy) implements Serializable {}

    public record RouteSwitch(String versionId, String originId, String destinationId, Integer alternativeNumber, Boolean active) implements Serializable {}

    public record LaneMaterial(String originId, String destinationId, String materialId) implements Serializable {}

    public record LaneFleet(String originId, String destinationId, String fleetId) implements Serializable {}

    public record Option(String id, String description) {}
    public record Options(List<Option> locations, List<Option> versions, List<Option> materials,
                          List<Option> vehicleTypes, List<Option> fleets) {}

    public record Config(
            List<Lane> lanes,
            List<Leg> legs,
            List<LaneRoute> alternatives,
            List<RouteStep> steps,
            List<VehicleCost> vehicleCosts,
            List<NetworkPolicy> versions,
            List<LanePolicy> overrides,
            List<RouteSwitch> switches,
            List<LaneMaterial> materials,
            List<LaneFleet> fleets) {}

    /** Preview uses the same selection and total as the planning projection. */
    public record Selection(String versionId, String originId, String destinationId,
                            Integer alternativeNumber, String vehicleTypeId) {}

    public record Quote(boolean active, Integer alternativeNumber, ModalTransporte primaryMode,
                        Double leadTimeDays, Double tripCost, String costSource, String warning, Double capacityPerPeriod, Double tripCapacity) implements Serializable {}
}
