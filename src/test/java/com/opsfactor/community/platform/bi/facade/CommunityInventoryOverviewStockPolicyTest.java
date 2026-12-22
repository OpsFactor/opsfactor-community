package com.opsfactor.community.platform.bi.facade;

import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.TipoLocation;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.supplyplanning.engine.SupplyPlanning;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class CommunityInventoryOverviewStockPolicyTest {

    @Test
    void convertsTheApplicableDaysLimitAndLeavesTheLastClosingWithoutACap() {

        var planType = Constantes.TipoPlano.PLANO_RESTRITO;
        var location = mock(Location.class);
        var material = mock(Material.class);
        var planningUnit = mock(UnitOfMeasure.class);
        var targetUnit = mock(UnitOfMeasure.class);
        var inventoryLine = mock(InventoryPlanItem.class);
        var policy = mock(PoliticaEstoquesProjection.class);
        var projection = mock(SupplyPlanningProjection.class);
        var calendar = mock(Calendario.class);
        var profile = mock(SupplyPlanExecutionProfile.class);
        var parameters = mock(CadastroEParametrosProjection.class);
        var conversion = mock(UnidadeMedidaProjection.class);

        when(location.getTipoLocation()).thenReturn(TipoLocation.INTERNA);
        when(projection.getLocation()).thenReturn(location);
        when(projection.getPoliticaEstoquesProjection()).thenReturn(policy);
        when(projection.getPerfilExecucaoSupplyPlanConsiderado()).thenReturn(profile);
        when(projection.getCadastroEParametrosProjection()).thenReturn(parameters);
        when(projection.getConversaoUnidadeMedidaProjection()).thenReturn(conversion);
        when(projection.getCalendario()).thenReturn(calendar);
        when(calendar.getPosicaoPeriodoFinalFuturo()).thenReturn(2);
        when(profile.getModeloEstoqueTarget()).thenReturn(SupplyPlanExecutionProfile.ModeloEstoqueTarget.MIN_MAX);
        when(profile.getTrataPoliticaEstoqueComoDrp(location)).thenReturn(true);
        when(parameters.getSNPUnidadeMedidaPadrao(material, location)).thenReturn(planningUnit);
        when(conversion.getConversaoParaUnidadeDestino(material, planningUnit, targetUnit)).thenReturn(2.0);
        for (int period : new int[]{1, 2}) {
            when(policy.temLimiteEstoqueCadastrado(period, material, location)).thenReturn(true);
            when(policy.getSNPEstoqueSegurancaDrpOuTargetKanban(period, material, location)).thenReturn(5.0);
            when(policy.getSNPEstoqueMaximoDrp(period, material, location)).thenReturn(15.0);
            when(policy.getSNPModeloCalculoSafetyStock(period, material, location)).thenReturn(Constantes.SNPCalculoSafetyStock.DAYS);
        }

        var service = new CommunityInventoryOverviewService();
        try (var coverage = mockStatic(SupplyPlanning.class)) {
            coverage.when(() -> SupplyPlanning.getQuantidadeRelativaACoberturaEstoqueEmDias(
                    1, 15.0, location, material, planType, planningUnit, projection)).thenReturn(24.0);

            Double maximum = ReflectionTestUtils.invokeMethod(service, "getMaximumStock",
                    projection, material, 1, planType, inventoryLine, 2.0, targetUnit);
            Double lastClosingMaximum = ReflectionTestUtils.invokeMethod(service, "getMaximumStock",
                    projection, material, 2, planType, inventoryLine, 2.0, targetUnit);

            assertThat(CommunityInventoryOverviewService.classifyFreeStock(60, maximum).excess()).isEqualTo(12);
            assertThat(lastClosingMaximum).isNull();
        }

    }
}
