package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportNetwork.*;
import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;

/**
 * Natural keys keep network overrides independent from the physical itinerary.
 * The existing versioned lane rows remain the target of historical foreign keys.
 * All references in a submitted graph are validated together before writing.
 */
public final class TransportRows {

    private TransportRows() {}

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LaneKey implements Serializable {
        private String originId;
        private String destinationId;
    }

    @Entity(name = "NetworkLane")
    @Table(name = "transport_lane")
    @NoArgsConstructor
    @IdClass(LaneKey.class)
    public static class LaneRow {

        @Id
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Id
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Column(name = "route_active")
        private Boolean active;
        @Column(name = "lead_time_days")
        private Double leadTimeDays;

        /** Update only non-key fields of an already loaded row. */
        public void update(Lane value) {

            active = value.active();
            leadTimeDays = value.leadTimeDays();

        }

        public LaneRow(Lane value) {

            originId = value.originId();
            destinationId = value.destinationId();
            active = value.active();
            leadTimeDays = value.leadTimeDays();

        }

        public Lane value() {

            return new Lane(originId, destinationId, active, leadTimeDays);

        }

    }

    @Entity(name = "NetworkLeg")
    @Table(name = "transport_leg")
    @NoArgsConstructor
    public static class LegRow {

        @Id
        @Column(name = "leg_id", length = 100)
        private String legId;
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Enumerated(EnumType.STRING)
        @Column(name = "route_mode")
        private ModalTransporte mode;
        @Column(name = "transit_days")
        private Double transitDays;
        @Column(name = "distance_km")
        private Double distanceKm;
        @Column(name = "trip_cost")
        private Double tripCost;

        /** Update only non-key fields of an already loaded row. */
        public void update(Leg value) {

            originId = value.originId();
            destinationId = value.destinationId();
            mode = value.mode();
            transitDays = value.transitDays();
            distanceKm = value.distanceKm();
            tripCost = value.tripCost();

        }

        public LegRow(Leg value) {

            legId = value.legId();
            originId = value.originId();
            destinationId = value.destinationId();
            mode = value.mode();
            transitDays = value.transitDays();
            distanceKm = value.distanceKm();
            tripCost = value.tripCost();

        }

        public Leg value() {

            return new Leg(legId, originId, destinationId, mode, transitDays, distanceKm, tripCost);

        }

    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LaneRouteKey implements Serializable {
        private String originId;
        private String destinationId;
        private Integer alternativeNumber;
    }

    @Entity(name = "NetworkLaneRoute")
    @Table(name = "transport_lane_route")
    @NoArgsConstructor
    @IdClass(LaneRouteKey.class)
    public static class LaneRouteRow {

        @Id
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Id
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Column(name = "alternative_number")
        private Integer alternativeNumber;
        @Enumerated(EnumType.STRING)
        @Column(name = "primary_mode")
        private ModalTransporte primaryMode;
        @Column(name = "route_active")
        private Boolean active;
        @Column(name = "lead_time_days")
        private Double leadTimeDays;
        @Column(name = "trip_cost")
        private Double tripCost;
        @Column(name = "capacity_per_period")
        private Double capacityPerPeriod;
        @Column(name = "trip_capacity")
        private Double tripCapacity;

        /** Update only non-key fields of an already loaded row. */
        public void update(LaneRoute value) {

            primaryMode = value.primaryMode();
            active = value.active();
            leadTimeDays = value.leadTimeDays();
            tripCost = value.tripCost();
            capacityPerPeriod = value.capacityPerPeriod();
            tripCapacity = value.tripCapacity();

        }

        public LaneRouteRow(LaneRoute value) {

            originId = value.originId();
            destinationId = value.destinationId();
            alternativeNumber = value.alternativeNumber();
            primaryMode = value.primaryMode();
            active = value.active();
            leadTimeDays = value.leadTimeDays();
            tripCost = value.tripCost();
            capacityPerPeriod = value.capacityPerPeriod();
            tripCapacity = value.tripCapacity();

        }

        public LaneRoute value() {

            return new LaneRoute(originId, destinationId, alternativeNumber, primaryMode, active, leadTimeDays, tripCost, capacityPerPeriod, tripCapacity);

        }

    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class RouteStepKey implements Serializable {
        private String originId;
        private String destinationId;
        private Integer alternativeNumber;
        private Integer sequence;
    }

    @Entity(name = "NetworkRouteStep")
    @Table(name = "transport_route_step")
    @NoArgsConstructor
    @IdClass(RouteStepKey.class)
    public static class RouteStepRow {

        @Id
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Id
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Column(name = "alternative_number")
        private Integer alternativeNumber;
        @Column(name = "route_sequence")
        private Integer sequence;
        @Column(name = "leg_id", length = 100)
        private String legId;
        @Column(name = "transfer_days")
        private Double transferDays;

        /** Update only non-key fields of an already loaded row. */
        public void update(RouteStep value) {

            legId = value.legId();
            transferDays = value.transferDays();

        }

        public RouteStepRow(RouteStep value) {

            originId = value.originId();
            destinationId = value.destinationId();
            alternativeNumber = value.alternativeNumber();
            sequence = value.sequence();
            legId = value.legId();
            transferDays = value.transferDays();

        }

        public RouteStep value() {

            return new RouteStep(originId, destinationId, alternativeNumber, sequence, legId, transferDays);

        }

    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class VehicleCostKey implements Serializable {
        private String legId;
        private String vehicleTypeId;
    }

    @Entity(name = "NetworkVehicleCost")
    @Table(name = "transport_leg_vehicle_cost")
    @NoArgsConstructor
    @IdClass(VehicleCostKey.class)
    public static class VehicleCostRow {

        @Id
        @Column(name = "leg_id", length = 100)
        private String legId;
        @Id
        @Column(name = "vehicle_type_id", length = 100)
        private String vehicleTypeId;
        @Column(name = "trip_cost")
        private Double tripCost;

        /** Update only non-key fields of an already loaded row. */
        public void update(VehicleCost value) {

            tripCost = value.tripCost();

        }

        public VehicleCostRow(VehicleCost value) {

            legId = value.legId();
            vehicleTypeId = value.vehicleTypeId();
            tripCost = value.tripCost();

        }

        public VehicleCost value() {

            return new VehicleCost(legId, vehicleTypeId, tripCost);

        }

    }

    @Entity(name = "NetworkNetworkPolicy")
    @Table(name = "transport_network_policy")
    @NoArgsConstructor
    public static class NetworkPolicyRow {

        @Id
        @Column(name = "version_id", length = 100)
        private String versionId;
        @Column(name = "include_unspecified")
        private Boolean includeUnspecified;

        /** Update only non-key fields of an already loaded row. */
        public void update(NetworkPolicy value) {

            includeUnspecified = value.includeUnspecified();

        }

        public NetworkPolicyRow(NetworkPolicy value) {

            versionId = value.versionId();
            includeUnspecified = value.includeUnspecified();

        }

        public NetworkPolicy value() {

            return new NetworkPolicy(versionId, includeUnspecified);

        }

    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LanePolicyKey implements Serializable {
        private String versionId;
        private String originId;
        private String destinationId;
    }

    @Entity(name = "NetworkLanePolicy")
    @Table(name = "transport_lane_policy")
    @NoArgsConstructor
    @IdClass(LanePolicyKey.class)
    public static class LanePolicyRow {

        @Id
        @Column(name = "version_id", length = 100)
        private String versionId;
        @Id
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Id
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Column(name = "route_active")
        private Boolean active;
        @Enumerated(EnumType.STRING)
        @Column(name = "material_policy")
        private MaterialPolicy materialPolicy;


        /** Update only non-key fields of an already loaded row. */
        public void update(LanePolicy value) {

            active = value.active();
            materialPolicy = value.materialPolicy();

        }

        public LanePolicyRow(LanePolicy value) {

            versionId = value.versionId();
            originId = value.originId();
            destinationId = value.destinationId();
            active = value.active();
            materialPolicy = value.materialPolicy();

        }

        public LanePolicy value() {

            return new LanePolicy(versionId, originId, destinationId, active, materialPolicy);

        }

    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class RouteSwitchKey implements Serializable {
        private String versionId;
        private String originId;
        private String destinationId;
        private Integer alternativeNumber;
    }

    @Entity(name = "NetworkRouteSwitch")
    @Table(name = "transport_route_switch")
    @NoArgsConstructor
    @IdClass(RouteSwitchKey.class)
    public static class RouteSwitchRow {

        @Id
        @Column(name = "version_id", length = 100)
        private String versionId;
        @Id
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Id
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Column(name = "alternative_number")
        private Integer alternativeNumber;
        @Column(name = "route_active")
        private Boolean active;

        /** Update only non-key fields of an already loaded row. */
        public void update(RouteSwitch value) {

            active = value.active();

        }

        public RouteSwitchRow(RouteSwitch value) {

            versionId = value.versionId();
            originId = value.originId();
            destinationId = value.destinationId();
            alternativeNumber = value.alternativeNumber();
            active = value.active();

        }

        public RouteSwitch value() {

            return new RouteSwitch(versionId, originId, destinationId, alternativeNumber, active);

        }

    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LaneMaterialKey implements Serializable {
        private String originId;
        private String destinationId;
        private String materialId;
    }

    @Entity(name = "NetworkLaneMaterial")
    @Table(name = "transport_lane_material")
    @NoArgsConstructor
    @IdClass(LaneMaterialKey.class)
    public static class LaneMaterialRow {

        @Id
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Id
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Id
        @Column(name = "material_id", length = 100)
        private String materialId;

        public LaneMaterialRow(LaneMaterial value) {

            originId = value.originId();
            destinationId = value.destinationId();
            materialId = value.materialId();

        }

        public LaneMaterial value() {

            return new LaneMaterial(originId, destinationId, materialId);

        }

    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LaneFleetKey implements Serializable {
        private String originId;
        private String destinationId;
        private String fleetId;
    }

    @Entity(name = "NetworkLaneFleet")
    @Table(name = "transport_lane_fleet")
    @NoArgsConstructor
    @IdClass(LaneFleetKey.class)
    public static class LaneFleetRow {

        @Id
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Id
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Id
        @Column(name = "fleet_id", length = 100)
        private String fleetId;

        public LaneFleetRow(LaneFleet value) {

            originId = value.originId();
            destinationId = value.destinationId();
            fleetId = value.fleetId();

        }

        public LaneFleet value() {

            return new LaneFleet(originId, destinationId, fleetId);

        }

    }

}
