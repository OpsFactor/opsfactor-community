package com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection;

import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfileInventoryPolicy;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfileInventoryPolicy.PerfilExecucaoPoliticaEstoquesCompositeKey;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.domain.InventoryPolicy;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.domain.MaterialLocationInventoryPolicy;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.domain.MaterialLocationInventoryPolicy.PoliticaEstoquesMaterialLocationCompositeKey;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.supplyplanning.configuration.repository.PerfilExecucaoPoliticaEstoquesRepository;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * Contrato Community da factory de politicas operacionais de estoque.
 *
 * <p>Inventory Policy Optimization pertence ao Enterprise, mas o Community
 * usa politicas material/location para safety stock operacional. Por isso a
 * factory deve aceitar lista vazia como ausencia de override e falhar cedo
 * quando o snapshot do repository vier estruturalmente quebrado.</p>
 */
class PoliticaEstoquesProjectionFactoryCommunityContractTest {

    @Test
    void factoryShouldAcceptEmptyRepositoryResultAsEmptyProjection() throws Exception {

        ProjectionFactoryFixture projectionFactoryFixture = criaProjectionFactoryFixture(Collections.emptyList());

        PoliticaEstoquesProjection politicaEstoquesProjection =
                projectionFactoryFixture.politicaEstoquesProjectionFactory()
                        .getPoliticaEstoquesProjection(
                                getCalendarioTeste(),
                                Mockito.mock(CadastroEParametrosProjection.class),
                                projectionFactoryFixture.perfilExecucaoSupplyPlan());

        Assertions.assertNotNull(politicaEstoquesProjection);
        Assertions.assertFalse(politicaEstoquesProjection.verificaSeHaPoliticaEstoquesMaterialLocationCadastrada());

    }

    private static ProjectionFactoryFixture criaProjectionFactoryFixture(
            List<SupplyPlanExecutionProfileInventoryPolicy> perfilExecucaoPoliticaEstoquesList) throws Exception {

        return criaProjectionFactoryFixture(criaPerfilExecucaoSupplyPlan(), perfilExecucaoPoliticaEstoquesList);

    }

    private static ProjectionFactoryFixture criaProjectionFactoryFixture(
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            List<SupplyPlanExecutionProfileInventoryPolicy> perfilExecucaoPoliticaEstoquesList) throws Exception {

        PoliticaEstoquesProjectionFactory politicaEstoquesProjectionFactory =
                new PoliticaEstoquesProjectionFactory();
        PerfilExecucaoPoliticaEstoquesRepository perfilExecucaoPoliticaEstoquesRepository =
                Mockito.mock(PerfilExecucaoPoliticaEstoquesRepository.class);
        Mockito.when(perfilExecucaoPoliticaEstoquesRepository.customFindByPerfilExecucaoSupplyPlan(
                        perfilExecucaoSupplyPlan.getId()))
                .thenReturn(perfilExecucaoPoliticaEstoquesList);
        setPrivateField(
                politicaEstoquesProjectionFactory,
                "perfilExecucaoPoliticaEstoquesRepository",
                perfilExecucaoPoliticaEstoquesRepository);

        return new ProjectionFactoryFixture(
                politicaEstoquesProjectionFactory,
                perfilExecucaoSupplyPlan);

    }

    private static SupplyPlanExecutionProfile criaPerfilExecucaoSupplyPlan() {

        SupplyPlanExecutionProfile perfilExecucaoSupplyPlan = new SupplyPlanExecutionProfile();
        perfilExecucaoSupplyPlan.setId("PROFILE");

        return perfilExecucaoSupplyPlan;

    }

    private static InventoryPolicy criaPoliticaEstoques(String id) {

        InventoryPolicy politicaEstoques = new InventoryPolicy();
        politicaEstoques.setId(id);

        return politicaEstoques;

    }

    private static SupplyPlanExecutionProfileInventoryPolicy criaPerfilExecucaoPoliticaEstoques(
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            InventoryPolicy politicaEstoques) {

        return new SupplyPlanExecutionProfileInventoryPolicy(
                new PerfilExecucaoPoliticaEstoquesCompositeKey(
                        perfilExecucaoSupplyPlan,
                        politicaEstoques));

    }

    private static MaterialLocationInventoryPolicy criaPoliticaEstoquesMaterialLocation(
            InventoryPolicy politicaEstoques) {

        Material material = new Material();
        material.setId("MAT");
        Location location = new Location();
        location.setId("LOC");

        return new MaterialLocationInventoryPolicy(
                new PoliticaEstoquesMaterialLocationCompositeKey(
                        politicaEstoques,
                        material,
                        location));

    }

    private static CalendarioSimples getCalendarioTeste() {

        return CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.DIARIO,
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 1, 3, 0, 0));

    }

    private static void setPrivateField(
            Object target,
            String fieldName,
            Object value) throws Exception {

        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);

    }

    private record ProjectionFactoryFixture(
            PoliticaEstoquesProjectionFactory politicaEstoquesProjectionFactory,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan) {
    }

}
