package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneNetwork.*;
import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;

/**
 * Natural keys keep network overrides independent from the shared lane.
 * The existing versioned lane rows remain the target of historical foreign keys.
 * All references in a submitted graph are validated together before writing.
 */
public final class LaneRows {

    private LaneRows() {}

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
        /** Update only non-key fields of an already loaded row. */
        public void update(LanePolicy value) {

            active = value.active();

        }

        public LanePolicyRow(LanePolicy value) {

            versionId = value.versionId();
            originId = value.originId();
            destinationId = value.destinationId();
            active = value.active();

        }

        public LanePolicy value() {

            return new LanePolicy(versionId, originId, destinationId, active);

        }

    }

}
