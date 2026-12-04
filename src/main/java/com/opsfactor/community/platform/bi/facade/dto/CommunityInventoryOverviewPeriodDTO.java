package com.opsfactor.community.platform.bi.facade.dto;

import java.time.LocalDateTime;

/** Um bucket físico fechado do Inventory Overview Community. */
public record CommunityInventoryOverviewPeriodDTO(
        LocalDateTime periodEnd,
        double constrainedProjectedStock,
        double unconstrainedProjectedStock,
        double constrainedDaysOfSupply,
        double unconstrainedDaysOfSupply,
        double constrainedPhysicalStock,
        double unconstrainedPhysicalStock,
        double blockedStock,
        double committedStock,
        double constrainedHealthyStock,
        double unconstrainedHealthyStock,
        double constrainedExcessStock,
        double unconstrainedExcessStock,
        double constrainedUnclassifiedStock,
        double unconstrainedUnclassifiedStock) {
}
