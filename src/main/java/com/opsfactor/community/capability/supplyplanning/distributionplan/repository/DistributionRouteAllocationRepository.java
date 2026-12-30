package com.opsfactor.community.capability.supplyplanning.distributionplan.repository;

import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionRouteAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Leitura única da fotografia de rotas sem navegação para o cadastro corrente. */
public interface DistributionRouteAllocationRepository extends JpaRepository<DistributionRouteAllocation, DistributionRouteAllocation.Key> {

    @Transactional(readOnly = true)
    @Query("select a from DistributionRouteAllocation a where a.key.supplyPlanId = :planId "
            + "order by a.key.shippedAt, a.key.receivedAt, a.key.originId, a.key.destinationId, "
            + "a.key.materialId, a.key.routeNumber")
    List<DistributionRouteAllocation> findAllBySupplyPlanId(@Param("planId") Long planId);
}
