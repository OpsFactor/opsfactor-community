package com.opsfactor.community.capability.supplyplanning.configuration.facade.mapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.opsfactor.community.platform.utility.Constantes;
import java.util.Set;
import com.opsfactor.community.capability.masterdata.calendar.profile.domain.SimpleCalendarProfile;
import com.opsfactor.community.capability.supplyplanning.configuration.facade.dto.PerfilExecucaoSupplyPlanDTO;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.test.util.ReflectionTestUtils;

/** Verifica o contrato bidirecional das preferencias Finance persistidas no perfil compartilhado. */
class PerfilExecucaoSupplyPlanAutoMapperTest {

    private final PerfilExecucaoSupplyPlanAutoMapper perfilExecucaoSupplyPlanAutoMapper =
            Mappers.getMapper(PerfilExecucaoSupplyPlanAutoMapper.class);

    /** A configuração privada não é anunciada nem editável no perfil Community. */
    @Test
    void shouldOmitDeliveryFrequencyFromCommunityJsonAndIgnoreWrites() {

        var profile = new SupplyPlanExecutionProfile();
        profile.setFrotaIdsConsideradas(Set.of("FLEET"));
        profile.setAlocaTransferenciasNasFrotas(true);
        profile.setArredondaAlocacaoVeiculos(true);
        profile.setEnforceMinimumDeliveryFrequency(true);
        Assertions.assertTrue(profile.getEnforceMinimumDeliveryFrequency());

        var dto = perfilExecucaoSupplyPlanAutoMapper.converte(profile);
        Assertions.assertNull(dto.getEnforceMinimumDeliveryFrequency());
        Assertions.assertFalse(new ObjectMapper().valueToTree(dto).has("enforceMinimumDeliveryFrequency"));

        dto.setEnforceMinimumDeliveryFrequency(true);
        var mapped = perfilExecucaoSupplyPlanAutoMapper.converte(dto);
        Assertions.assertNull(ReflectionTestUtils.getField(mapped, "enforceMinimumDeliveryFrequency"));

    }

    @Test
    void shouldMapProfitLossPreferencesInBothDirections() {

        SupplyPlanExecutionProfile perfilExecucaoSupplyPlan = new SupplyPlanExecutionProfile();
        perfilExecucaoSupplyPlan.setGenerateProfitLoss(true);
        perfilExecucaoSupplyPlan.setAllowSalesProfitLossBomRetroaction(false);

        PerfilExecucaoSupplyPlanDTO dto = perfilExecucaoSupplyPlanAutoMapper.converte(perfilExecucaoSupplyPlan);

        Assertions.assertTrue(dto.getGenerateProfitLoss());
        Assertions.assertEquals(SupplyPlanExecutionProfile.ProfitLossPriceSource.CURRENT_PRICES,
                dto.getProfitLossPriceSource());
        Assertions.assertFalse(dto.getAllowSalesProfitLossBomRetroaction());

        PerfilExecucaoSupplyPlanDTO reverseDto = new PerfilExecucaoSupplyPlanDTO();
        reverseDto.setGenerateProfitLoss(false);
        reverseDto.setProfitLossPriceSource(SupplyPlanExecutionProfile.ProfitLossPriceSource.DEMAND_PLAN);
        reverseDto.setAllowSalesProfitLossBomRetroaction(true);

        SupplyPlanExecutionProfile reverseProfile = perfilExecucaoSupplyPlanAutoMapper.converte(reverseDto);

        Assertions.assertFalse(reverseProfile.getGenerateProfitLoss());
        Assertions.assertEquals(SupplyPlanExecutionProfile.ProfitLossPriceSource.DEMAND_PLAN,
                reverseProfile.getProfitLossPriceSource());
        Assertions.assertTrue(reverseProfile.getAllowSalesProfitLossBomRetroaction());

    }

    @Test
    void shouldNeutralizeEnterpriseOptimizerScalarDefaultsInCommunityDto() {

        SupplyPlanExecutionProfile defaultProfile = new SupplyPlanExecutionProfile();
        PerfilExecucaoSupplyPlanDTO defaultDto = perfilExecucaoSupplyPlanAutoMapper.converte(defaultProfile);

        /*
         * A entidade compartilhada ainda oferece defaults historicos por seus
         * getters. O DTO publico deve neutraliza-los para que a listagem de um
         * perfil Community nao pareca ativar optimizer, Greenfield ou detailed
         * scheduling e nao seja rejeitada pela propria facade.
         */
        Assertions.assertNull(defaultDto.getEntityTabuRatio());
        Assertions.assertNull(defaultDto.getAcceptedCountLimit());
        Assertions.assertFalse(defaultDto.getConsiderBudgetForGreenfieldLocationActivation());
        Assertions.assertNull(defaultDto.getGreenfieldLocationActivationBudget());
        Assertions.assertFalse(defaultDto.getRoundProductionAndSetupsToDetailedPlanBucket());

    }

    @Test
    void shouldFixCommunityHeuristicPipelineAndProTabs() {

        SupplyPlanExecutionProfile defaultProfile = new SupplyPlanExecutionProfile();
        defaultProfile.setGeraPlanoIrrestrito(false);
        defaultProfile.setHeuristicUnconstrainedPlanCapacityLeveling(false);
        defaultProfile.setIgnoraRestricaoProducaoIrrestrito(true);
        defaultProfile.setLocationsClienteApenasPropagamDemanda(true);
        defaultProfile.setModoPropagacaoDemanda(
                SupplyPlanExecutionProfile.ModoPropagacaoDemanda.PROPAGACAO_DEMANDA_LOCATIONS_INTERNAS);

        PerfilExecucaoSupplyPlanDTO communityDto =
                perfilExecucaoSupplyPlanAutoMapper.converte(defaultProfile);

        Assertions.assertTrue(communityDto.getAutomaticallyRunConstrainedPlan());
        Assertions.assertTrue(communityDto.getGenerateUnconstrainedPlan());
        Assertions.assertTrue(communityDto.getHeuristicUnconstrainedPlanCapacityLeveling());
        Assertions.assertFalse(communityDto.getIgnoreProductionConstraintsForUnconstrainedPlan());
        Assertions.assertFalse(communityDto.getConsolidateClientDemand());
        Assertions.assertNull(communityDto.getDemandConsolidationMode());

        PerfilExecucaoSupplyPlanDTO proDto = new PerfilExecucaoSupplyPlanDTO();
        proDto.setAutomaticallyRunConstrainedPlan(false);
        proDto.setGenerateUnconstrainedPlan(false);
        proDto.setHeuristicUnconstrainedPlanCapacityLeveling(false);
        proDto.setIgnoreProductionConstraintsForUnconstrainedPlan(true);
        proDto.setConsolidateClientDemand(true);
        proDto.setDemandConsolidationMode(
                SupplyPlanExecutionProfile.ModoPropagacaoDemanda.PROPAGACAO_DEMANDA_REGIOES_COMERCIAIS);

        SupplyPlanExecutionProfile communityProfile =
                perfilExecucaoSupplyPlanAutoMapper.converte(proDto);

        Assertions.assertTrue(communityProfile.getEncadeiaExecucaoPlanoRestrito());
        Assertions.assertTrue(communityProfile.getGeraPlanoIrrestrito());
        Assertions.assertTrue(communityProfile.getHeuristicUnconstrainedPlanCapacityLeveling());
        Assertions.assertFalse(communityProfile.getIgnoraRestricaoProducaoIrrestrito());
        Assertions.assertFalse(communityProfile.getLocationsClienteApenasPropagamDemanda());
        Assertions.assertNull(ReflectionTestUtils.getField(
                communityProfile,
                "modoPropagacaoDemanda"));

    }

    /**
     * O DTO e compartilhado com o overlay Enterprise, mas o Community nao pode
     * materializar nem persistir a capability privada de sequenciamento.
     */
    @Test
    void shouldNeutralizeEnterpriseCpSatCapabilitiesInBothCommunityMapperDirections() {

        SupplyPlanExecutionProfile perfilExecucaoSupplyPlan = new SupplyPlanExecutionProfile();
        perfilExecucaoSupplyPlan.setModoExecucao(SupplyPlanExecutionProfile.ModoExecucao.OTIMIZADOR);
        perfilExecucaoSupplyPlan.setEnableLineSequencing(true);
        perfilExecucaoSupplyPlan.setEnableGreenfieldBrownfield(true);

        PerfilExecucaoSupplyPlanDTO dto = perfilExecucaoSupplyPlanAutoMapper.converte(perfilExecucaoSupplyPlan);

        Assertions.assertFalse(dto.getEnableLineSequencing());
        Assertions.assertFalse(dto.getEnableGreenfieldBrownfield());

        PerfilExecucaoSupplyPlanDTO dtoEnterprise = new PerfilExecucaoSupplyPlanDTO();
        dtoEnterprise.setExecutionModel(SupplyPlanExecutionProfile.ModoExecucao.OTIMIZADOR);
        dtoEnterprise.setEnableLineSequencing(true);
        dtoEnterprise.setEnableGreenfieldBrownfield(true);

        SupplyPlanExecutionProfile perfilExecucaoSupplyPlanCommunity =
                perfilExecucaoSupplyPlanAutoMapper.converte(dtoEnterprise);

        Assertions.assertFalse(perfilExecucaoSupplyPlanCommunity.getEnableLineSequencing());
        Assertions.assertFalse(perfilExecucaoSupplyPlanCommunity.getEnableGreenfieldBrownfield());

    }

    /** Calendar ID is carried by the read DTO; resolving the recipe belongs to the facade. */
    @Test
    void shouldMapCalendarIdentityWithoutRecreatingTheRecipeFromLegacyFields() {

        SupplyPlanExecutionProfile profile = new SupplyPlanExecutionProfile();
        profile.setPerfilCalendario(new SimpleCalendarProfile("CALENDAR_TEST", Constantes.TamanhoBucket.DIARIO, 30));
        PerfilExecucaoSupplyPlanDTO dto = perfilExecucaoSupplyPlanAutoMapper.converte(profile);
        Assertions.assertEquals("CALENDAR_TEST", dto.getCalendarProfileId());

        PerfilExecucaoSupplyPlanDTO input = new PerfilExecucaoSupplyPlanDTO();
        input.setCalendarProfileId("CALENDAR_TEST");
        input.setPlanHorizonInDays(999);
        SupplyPlanExecutionProfile mapped = perfilExecucaoSupplyPlanAutoMapper.converte(input);
        Assertions.assertNull(mapped.getPerfilCalendario(), "The mapper must not fabricate a partial calendar entity.");

    }

}
