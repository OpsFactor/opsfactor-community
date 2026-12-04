package com.opsfactor.community.capability.supplyplanning.supplyplan.service;

import com.opsfactor.community.capability.supplyplanning.distributionplan.repository.DistributionPlanLegacyBaselineRequirement;
import com.opsfactor.community.capability.supplyplanning.distributionplan.repository.DistributionPlanItemRepository;
import com.opsfactor.community.capability.supplyplanning.productionplan.repository.ProductionPlanLinhaRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

/**
 * Contrato do gate que separa definitivamente series baseline persistidas das
 * colunas canonicas de Supply Planning.
 */
class SupplyPlanPersistedBaselinePreflightTest {

    @Test
    void canonicalSupplyPlanShouldCheckOnlyTheRemainingLegacySeries() {

        DistributionPlanItemRepository distributionPlanItemRepository =
                Mockito.mock(DistributionPlanItemRepository.class);
        ProductionPlanLinhaRepository productionPlanLinhaRepository =
                Mockito.mock(ProductionPlanLinhaRepository.class);
        stubEmptyRequirements(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);

        SupplyPlanPersistedBaselinePreflight preflight = getPreflight(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);

        Assertions.assertDoesNotThrow(
                () -> preflight.assertSupplyPlanReadyForCanonicalRuntime(41L));

        ArgumentCaptor<Set<Long>> supplyPlanIdCaptor = ArgumentCaptor.forClass(Set.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        Mockito.verify(distributionPlanItemRepository)
                .findLegacyBaselineRequirementsBySupplyPlanIdIn(
                        supplyPlanIdCaptor.capture(),
                        pageableCaptor.capture());
        Mockito.verify(productionPlanLinhaRepository)
                .findLegacyBaselineRequirementsBySupplyPlanIdIn(
                        Mockito.eq(Set.of(41L)),
                        Mockito.any(Pageable.class));
        Mockito.verify(distributionPlanItemRepository)
                .countLegacyBaselineRequirementsBySupplyPlanIdIn(Set.of(41L));
        Mockito.verify(productionPlanLinhaRepository)
                .countLegacyBaselineRequirementsBySupplyPlanIdIn(Set.of(41L));
        Assertions.assertEquals(Set.of(41L), supplyPlanIdCaptor.getValue());
        Assertions.assertEquals(0, pageableCaptor.getValue().getPageNumber());
        Assertions.assertEquals(25, pageableCaptor.getValue().getPageSize());

    }

    @Test
    void zeroLegacyColumnsShouldNotBlockBecauseTheyCannotAffectCanonicalSeries() {

        DistributionPlanItemRepository distributionPlanItemRepository =
                Mockito.mock(DistributionPlanItemRepository.class);
        ProductionPlanLinhaRepository productionPlanLinhaRepository =
                Mockito.mock(ProductionPlanLinhaRepository.class);
        stubEmptyRequirements(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);

        DistributionPlanLegacyBaselineRequirement distributionRequirement =
                Mockito.mock(DistributionPlanLegacyBaselineRequirement.class);
        Mockito.when(distributionRequirement.getPlannedOrderBaselineUnconstrained())
                .thenReturn(0.0f);
        Mockito.when(distributionPlanItemRepository.findLegacyBaselineRequirementsBySupplyPlanIdIn(
                        Mockito.eq(Set.of(41L)),
                        Mockito.any(Pageable.class)))
                .thenReturn(List.of(distributionRequirement));

        SupplyPlanPersistedBaselinePreflight preflight = getPreflight(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);

        Assertions.assertDoesNotThrow(
                () -> preflight.assertSupplyPlanReadyForCanonicalRuntime(41L));

    }

    @Test
    void invalidSupplyPlanIdShouldFailBeforeRepositories() {

        DistributionPlanItemRepository distributionPlanItemRepository =
                Mockito.mock(DistributionPlanItemRepository.class);
        ProductionPlanLinhaRepository productionPlanLinhaRepository =
                Mockito.mock(ProductionPlanLinhaRepository.class);
        SupplyPlanPersistedBaselinePreflight preflight = getPreflight(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);

        IllegalArgumentException exception = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> preflight.assertSupplyPlanReadyForCanonicalRuntime(null));

        Assertions.assertEquals(
                "Supply Plan persisted baseline preflight requires a positive Supply Plan id.",
                exception.getMessage());
        Mockito.verifyNoInteractions(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);

    }

    @Test
    void selectedPreviewShouldReadAndReportOnlyTheRequestedSupplySeries() {

        DistributionPlanItemRepository distributionPlanItemRepository =
                Mockito.mock(DistributionPlanItemRepository.class);
        ProductionPlanLinhaRepository productionPlanLinhaRepository =
                Mockito.mock(ProductionPlanLinhaRepository.class);
        stubEmptyRequirements(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);
        SupplyPlanPersistedBaselinePreflight preflight = getPreflight(
                distributionPlanItemRepository,
                productionPlanLinhaRepository);

        SupplyPlanPersistedBaselinePreflight.SupplyPlanPersistedBaselinePreflightReport report = preflight
                .inspectSupplyPlanIdsForSeries(
                        Set.of(41L),
                        Set.of(SupplyPlanPersistedBaselineSeries.DISTRIBUTION));

        Assertions.assertEquals(0, report.inventoryPlanReport().totalIssueCount());
        Assertions.assertEquals(0, report.distributionPlanReport().totalIssueCount());
        Assertions.assertEquals(0, report.productionPlanReport().totalIssueCount());
        Mockito.verify(distributionPlanItemRepository)
                .findLegacyBaselineRequirementsBySupplyPlanIdIn(Set.of(41L), Pageable.ofSize(25));
        Mockito.verify(distributionPlanItemRepository)
                .countLegacyBaselineRequirementsBySupplyPlanIdIn(Set.of(41L));
        Mockito.verifyNoInteractions(productionPlanLinhaRepository);

    }

    private static void stubEmptyRequirements(
            DistributionPlanItemRepository distributionPlanItemRepository,
            ProductionPlanLinhaRepository productionPlanLinhaRepository) {

        Mockito.when(distributionPlanItemRepository.findLegacyBaselineRequirementsBySupplyPlanIdIn(
                        Mockito.anySet(),
                        Mockito.any(Pageable.class)))
                .thenReturn(List.of());
        Mockito.when(productionPlanLinhaRepository.findLegacyBaselineRequirementsBySupplyPlanIdIn(
                        Mockito.anySet(),
                        Mockito.any(Pageable.class)))
                .thenReturn(List.of());
        Mockito.when(distributionPlanItemRepository.countLegacyBaselineRequirementsBySupplyPlanIdIn(
                        Mockito.anySet()))
                .thenReturn(0L);
        Mockito.when(productionPlanLinhaRepository.countLegacyBaselineRequirementsBySupplyPlanIdIn(
                        Mockito.anySet()))
                .thenReturn(0L);

    }

    private static SupplyPlanPersistedBaselinePreflight getPreflight(
            DistributionPlanItemRepository distributionPlanItemRepository,
            ProductionPlanLinhaRepository productionPlanLinhaRepository) {

        SupplyPlanPersistedBaselinePreflight preflight =
                new SupplyPlanPersistedBaselinePreflight();
        ReflectionTestUtils.setField(
                preflight,
                "distributionPlanItemRepository",
                distributionPlanItemRepository);
        ReflectionTestUtils.setField(
                preflight,
                "productionPlanLinhaRepository",
                productionPlanLinhaRepository);
        return preflight;

    }

}
