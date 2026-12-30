package com.opsfactor.community.capability.supplyplanning.distributionplan.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.ModalTransporte;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Fotografia de uma rota efetivamente utilizada. Os IDs identificam a linha
 * publicada mesmo se a rede ou a composição do itinerário mudar depois.
 */
@Entity
@Table(name = "distribution_route_allocation", indexes = @Index(
        name = "idx_distribution_route_plan", columnList = "supply_plan_id, shipped_at, received_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DistributionRouteAllocation {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "supply_plan_id")
        private Long supplyPlanId;
        @Column(name = "origin_id", length = 100)
        private String originId;
        @Column(name = "destination_id", length = 100)
        private String destinationId;
        @Column(name = "route_number")
        private Integer routeNumber;
        @Column(name = "material_id", length = 100)
        private String materialId;
        @Column(name = "shipped_at")
        private LocalDateTime shippedAt;
        @Column(name = "received_at")
        private LocalDateTime receivedAt;
    }

    @EmbeddedId
    private Key key;

    // A versão nula identifica linhas novas para saveAll, evitando um SELECT por chave atribuída.
    @Version
    private Long revision;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ModalTransporte mode;
    @Column(nullable = false)
    private String uomId;
    private Double unitCost;
    private double constrainedQuantity;
    private double unconstrainedQuantity;

    /** A unidade e o custo são os da linha final, após a conversão da quantidade do solver. */
    DistributionRouteAllocation(Key key, ModalTransporte mode, String uomId, Double unitCost) {

        this.key = key;
        this.mode = Objects.requireNonNull(mode, "Missing allocated route mode");
        this.uomId = Objects.requireNonNull(uomId, "Missing allocated route UOM");
        this.unitCost = unitCost;

    }

    /** Preserva a outra rodada quando o irrestrito é resolvido separadamente. */
    void accumulate(double quantity, boolean unconstrained, boolean constrained,
                    ModalTransporte mode, String uomId, Double unitCost) {

        if (this.mode != mode || !this.uomId.equals(uomId) || !Objects.equals(this.unitCost, unitCost)) {
            throw new IllegalStateException("Conflicting route attributes for " + key);
        }
        if (constrained) constrainedQuantity += quantity;
        if (unconstrained) unconstrainedQuantity += quantity;

    }
}
