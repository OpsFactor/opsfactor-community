package com.opsfactor.community.capability.demandplanning.configuration.projection.factory;

import com.opsfactor.community.capability.cluster.domain.location.ClusterLocations;
import com.opsfactor.community.capability.cluster.domain.produto.MaterialClusterDefinition;
import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanClusterParameters;
import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanningExecutionProfile;
import com.opsfactor.community.capability.configuration.projection.cluster.ClusterizacaoProjection;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;
import com.opsfactor.community.capability.configuration.projection.cluster.ClusterizacaoProjectionFactory;
import com.opsfactor.community.capability.demandplanning.configuration.projection.ParametrosDemandPlanProjection;
import com.opsfactor.community.capability.demandplanning.configuration.projection.aggregation.ParametrosDemandPlanNivelClusterProjection;
import com.opsfactor.community.capability.demandplanning.configuration.repository.ParametrosDemandPlanNivelClusterRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;

/**
 * Contrato Community da factory de parametros de Demand Planning.
 *
 * <p>A factory gera uma projection por combinacao cluster location/material e
 * usa parametros persistidos apenas quando existem. Este teste fixa duas
 * fronteiras importantes para o repositorio aberto: ausencia de parametros
 * continua gerando defaults validos, enquanto snapshots quebrados vindos do
 * repository/projection central falham antes dos mapas e loops paralelos.</p>
 */
public class ParametrosDemandPlanningProjectionFactoryTest {

    @Test
    public void circularSuccessionPolicyIsCopiedToGeneralSnapshotIncludingExplicitFalse() throws Exception {

        ClusterLocations locations = getClusterLocations(10L);
        MaterialClusterDefinition materials = getClusterMateriaisDemandPlanning(20L);
        var factory = getParametrosDemandPlanningProjectionFactory(
                getClusterizacaoProjection(List.of(locations), List.of(materials)), List.of());
        DemandPlanningExecutionProfile profile = new DemandPlanningExecutionProfile("DP_POLICY");
        var defaults = factory.getParametrosDemandPlanProjection(profile)
                .getParametrosDemandPlanNivelClusterProjection(locations, materials)
                .getParametrosGeraisDemandPlanningProjection();
        Assertions.assertTrue(defaults.getIgnorarSucessoesProdutoCirculares());
        profile.setIgnorarSucessoesProdutoCirculares(false);
        var strict = factory.getParametrosDemandPlanProjection(profile)
                .getParametrosDemandPlanNivelClusterProjection(locations, materials)
                .getParametrosGeraisDemandPlanningProjection();
        Assertions.assertFalse(strict.getIgnorarSucessoesProdutoCirculares());
        Assertions.assertTrue(defaults.getIgnorarSucessoesProdutoCirculares(),
                "The previous calculation snapshot must retain its own policy.");

    }

    @Test
    public void getParametrosDemandPlanProjectionShouldCreateDefaultProjectionWhenRepositoryIsEmpty() throws Exception {

        DemandPlanningExecutionProfile perfilExecucaoDemandPlan = new DemandPlanningExecutionProfile("DP_PROFILE");
        ClusterLocations clusterLocations = getClusterLocations(10L);
        MaterialClusterDefinition clusterMateriaisDemandPlanning =
                getClusterMateriaisDemandPlanning(20L);

        ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory =
                getParametrosDemandPlanningProjectionFactory(
                        getClusterizacaoProjection(
                                List.of(clusterLocations),
                                List.of(clusterMateriaisDemandPlanning)),
                        List.of());

        ParametrosDemandPlanProjection parametrosDemandPlanProjection =
                parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection(
                        perfilExecucaoDemandPlan);
        ParametrosDemandPlanNivelClusterProjection parametrosDemandPlanNivelClusterProjection =
                parametrosDemandPlanProjection.getParametrosDemandPlanNivelClusterProjection(
                        clusterLocations,
                        clusterMateriaisDemandPlanning);

        Assertions.assertNotNull(
                parametrosDemandPlanNivelClusterProjection,
                "Combinacao cluster location/material sem linha persistida deve gerar parametros default.");
        Assertions.assertEquals(
                perfilExecucaoDemandPlan,
                parametrosDemandPlanNivelClusterProjection.getPerfilExecucaoDemandPlan());
        Assertions.assertTrue(
                parametrosDemandPlanNivelClusterProjection.isUseExecutionProfileAutofitModel(),
                "Linha ausente deve materializar o default efetivo que permite o AutoFit do perfil no overlay Enterprise.");
        Assertions.assertEquals(
                1,
                parametrosDemandPlanProjection.getStreamParametrosDemandPlanNivelClusterProjection().count());

    }

    @Test
    public void getParametrosDemandPlanProjectionShouldMaterializeExecutionProfileAutofitOptOut()
            throws Exception {

        DemandPlanningExecutionProfile perfilExecucaoDemandPlan = new DemandPlanningExecutionProfile("DP_PROFILE");
        ClusterLocations clusterLocations = getClusterLocations(10L);
        MaterialClusterDefinition clusterMateriaisDemandPlanning =
                getClusterMateriaisDemandPlanning(20L);
        DemandPlanClusterParameters persistedParameters = getParametrosDemandPlanNivelCluster(
                perfilExecucaoDemandPlan,
                clusterMateriaisDemandPlanning.getId(),
                clusterLocations.getId());
        persistedParameters.setUseExecutionProfileAutofitModel(false);

        ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory =
                getParametrosDemandPlanningProjectionFactory(
                        getClusterizacaoProjection(
                                List.of(clusterLocations),
                                List.of(clusterMateriaisDemandPlanning)),
                        List.of(persistedParameters));

        ParametrosDemandPlanNivelClusterProjection clusterProjection =
                parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection(
                        perfilExecucaoDemandPlan)
                        .getParametrosDemandPlanNivelClusterProjection(
                                clusterLocations,
                                clusterMateriaisDemandPlanning);

        Assertions.assertFalse(
                clusterProjection.isUseExecutionProfileAutofitModel(),
                "Opt-out persistido deve chegar à projection para que o overlay Enterprise preserve o forecast manual.");

    }

    @Test
    public void executionProfileAutofitOptInShouldDefaultToTrueWhenPersistedValueIsNull() {

        DemandPlanClusterParameters parametrosDemandPlanNivelCluster =
                new DemandPlanClusterParameters();

        Assertions.assertTrue(
                parametrosDemandPlanNivelCluster.usesExecutionProfileAutofitModel(),
                "Null deve preservar compatibilidade com linhas existentes e significar opt-in ao AutoFit do perfil.");

    }

    @Test
    public void getParametrosDemandPlanProjectionShouldRejectMissingProfileBeforeRepository() throws Exception {

        ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory =
                getParametrosDemandPlanningProjectionFactory(
                        getClusterizacaoProjection(
                                List.of(getClusterLocations(10L)),
                                List.of(getClusterMateriaisDemandPlanning(20L))),
                        List.of());

        IllegalArgumentException missingProfileException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection((DemandPlanningExecutionProfile) null));
        Assertions.assertEquals(
                "Demand Planning execution profile is required.",
                missingProfileException.getMessage());

        IllegalArgumentException missingProfileIdException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection(
                        new DemandPlanningExecutionProfile("")));
        Assertions.assertEquals(
                "Demand Planning execution profile id is required.",
                missingProfileIdException.getMessage());

    }

    @Test
    public void getParametrosDemandPlanProjectionShouldRejectBrokenClusterProjectionBeforeParallelLoop() throws Exception {

        DemandPlanningExecutionProfile perfilExecucaoDemandPlan = new DemandPlanningExecutionProfile("DP_PROFILE");

        ParametrosDemandPlanningProjectionFactory nullProjectionFactory =
                getParametrosDemandPlanningProjectionFactory(null, List.of());

        IllegalStateException nullProjectionException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> nullProjectionFactory.getParametrosDemandPlanProjection(perfilExecucaoDemandPlan));
        Assertions.assertEquals(
                "Cluster/parameter projection returned null for Demand Planning parameters.",
                nullProjectionException.getMessage());

        ClusterizacaoProjection clusterizacaoProjection =
                getClusterizacaoProjection(
                        List.of(getClusterLocations(10L)),
                        List.of(getClusterMateriaisDemandPlanning(20L)));
        setPrivateField(clusterizacaoProjection, "clusterLocationsList", null);

        ParametrosDemandPlanningProjectionFactory nullLocationListFactory =
                getParametrosDemandPlanningProjectionFactory(clusterizacaoProjection, List.of());

        IllegalStateException nullLocationListException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> nullLocationListFactory.getParametrosDemandPlanProjection(perfilExecucaoDemandPlan));
        Assertions.assertEquals(
                "Demand Planning cluster location list returned null collection.",
                nullLocationListException.getMessage());

    }

    @Test
    public void getParametrosDemandPlanProjectionShouldRejectNullRepositoryCollectionBeforeMapBuild() throws Exception {

        ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory =
                getParametrosDemandPlanningProjectionFactory(
                        getClusterizacaoProjection(
                                List.of(getClusterLocations(10L)),
                                List.of(getClusterMateriaisDemandPlanning(20L))),
                        null);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection(
                        new DemandPlanningExecutionProfile("DP_PROFILE")));

        Assertions.assertEquals(
                "Demand Planning cluster-level parameter repository returned null collection for execution profile DP_PROFILE.",
                illegalStateException.getMessage());

    }

    @Test
    public void getParametrosDemandPlanProjectionShouldRejectBrokenRepositoryItemBeforeMapBuild() throws Exception {

        DemandPlanningExecutionProfile perfilExecucaoDemandPlan = new DemandPlanningExecutionProfile("DP_PROFILE");
        DemandPlanClusterParameters parametrosDemandPlanNivelCluster =
                new DemandPlanClusterParameters(
                        new DemandPlanClusterParameters.ParametrosDemandPlanNivelClusterCompositeKey(
                                perfilExecucaoDemandPlan,
                                getClusterMateriaisDemandPlanning(20L),
                                getClusterLocations(null)));

        ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory =
                getParametrosDemandPlanningProjectionFactory(
                        getClusterizacaoProjection(
                                List.of(getClusterLocations(10L)),
                                List.of(getClusterMateriaisDemandPlanning(20L))),
                        List.of(parametrosDemandPlanNivelCluster));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection(
                        perfilExecucaoDemandPlan));

        Assertions.assertEquals(
                "Demand Planning cluster-level parameter repository returned item without cluster location id at index 0.",
                illegalStateException.getMessage());

    }

    @Test
    public void getParametrosDemandPlanProjectionShouldRejectDuplicatedClusterKeyBeforeMapBuild()
            throws Exception {

        DemandPlanningExecutionProfile perfilExecucaoDemandPlan = new DemandPlanningExecutionProfile("DP_PROFILE");
        DemandPlanClusterParameters parametrosDemandPlanNivelClusterUm =
                getParametrosDemandPlanNivelCluster(perfilExecucaoDemandPlan, 20L, 10L);
        DemandPlanClusterParameters parametrosDemandPlanNivelClusterDois =
                getParametrosDemandPlanNivelCluster(perfilExecucaoDemandPlan, 20L, 10L);

        ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory =
                getParametrosDemandPlanningProjectionFactory(
                        getClusterizacaoProjection(
                                List.of(getClusterLocations(10L)),
                                List.of(getClusterMateriaisDemandPlanning(20L))),
                        List.of(
                                parametrosDemandPlanNivelClusterUm,
                                parametrosDemandPlanNivelClusterDois));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection(
                        perfilExecucaoDemandPlan));

        Assertions.assertEquals(
                "Demand Planning cluster-level parameter repository returned duplicated cluster key 10|20 for execution profile DP_PROFILE.",
                illegalStateException.getMessage());

    }

    @Test
    public void effectiveOriginSelectsOverridesBeforeIndexingLocalIdsAndCreatesFreshRuns() throws Exception {

        var profile = new DemandPlanningExecutionProfile("EXECUTION");
        profile.setPerfilClusterizacao(new ClusteringProfile("A", "Manual"));
        var locationB = getClusterLocations(10L);
        var materialB = getClusterMateriaisDemandPlanning(20L);
        locationB.setPerfilClusterizacao(new ClusteringProfile("B", "Saved origin"));
        materialB.setPerfilClusterizacao(locationB.getPerfilClusterizacao());
        var masters = new CadastroEParametrosProjection();
        setPrivateField(masters, "parametrosGlobais", new GlobalParameters());
        var classificationB = new ClusterizacaoProjection("B", masters);
        setPrivateField(classificationB, "clusterLocationsList", List.of(locationB));
        setPrivateField(classificationB, "clusterMateriaisList", List.of(materialB));
        var rowA = getParametrosDemandPlanNivelCluster(profile, 20L, 10L);
        rowA.getClusterLocations().setPerfilClusterizacao(profile.getPerfilClusterizacao());
        rowA.getClusterMateriaisDemandPlanning().setPerfilClusterizacao(profile.getPerfilClusterizacao());
        rowA.setUseExecutionProfileAutofitModel(true);
        var rowB = new DemandPlanClusterParameters(
                new DemandPlanClusterParameters.ParametrosDemandPlanNivelClusterCompositeKey(profile, materialB, locationB));
        rowB.setUseExecutionProfileAutofitModel(false);
        var repository = org.mockito.Mockito.mock(ParametrosDemandPlanNivelClusterRepository.class);
        org.mockito.Mockito.when(repository.findByPerfilExecucaoDemandPlanId("EXECUTION", "A")).thenReturn(List.of(rowA));
        org.mockito.Mockito.when(repository.findByPerfilExecucaoDemandPlanId("EXECUTION", "B")).thenReturn(List.of(rowB));
        var factory = getParametrosDemandPlanningProjectionFactory(classificationB, List.of());
        setPrivateField(factory, "parametrosDemandPlanNivelClusterRepository", repository);

        var runA = factory.getParametrosDemandPlanProjection(profile);
        var runB = factory.getParametrosDemandPlanProjection(profile);
        Assertions.assertSame(classificationB, runA.getClusterizacaoProjection());
        Assertions.assertFalse(runA.getParametrosDemandPlanNivelClusterProjection(locationB, materialB).isUseExecutionProfileAutofitModel());
        Assertions.assertThrows(IllegalStateException.class,
                () -> factory.getParametrosDemandPlanProjection(profile, new ClusteringProfile("A", "Old plan")));
        Assertions.assertSame(classificationB, factory.getParametrosDemandPlanProjection(profile,
                new ClusteringProfile("B", "Same origin")).getClusterizacaoProjection());
        Assertions.assertNotSame(runA, runB);
        Assertions.assertNotSame(runA.getParametrosDemandPlanNivelClusterProjection(locationB, materialB),
                runB.getParametrosDemandPlanNivelClusterProjection(locationB, materialB));
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.times(4)).findByPerfilExecucaoDemandPlanId("EXECUTION", "B");
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).findByPerfilExecucaoDemandPlanId("EXECUTION", "A");
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).findByPerfilExecucaoDemandPlanId("EXECUTION");

    }

    private static ParametrosDemandPlanningProjectionFactory getParametrosDemandPlanningProjectionFactory(
            ClusterizacaoProjection clusterizacaoProjection,
            List<DemandPlanClusterParameters> parametrosDemandPlanNivelClusterList) throws Exception {

        ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory =
                new ParametrosDemandPlanningProjectionFactory() {
                    @Override
                    protected String getPerfilClusterizacaoIdEfetivo(DemandPlanningExecutionProfile profile) {
                        return clusterizacaoProjection == null ? ClusteringProfile.ID_LEGADO : clusterizacaoProjection.getPerfilClusterizacaoId();
                    }
                };
        setPrivateField(
                parametrosDemandPlanningProjectionFactory,
                "clusterizacaoProjectionFactory",
                new TestClusterizacaoProjectionFactory(clusterizacaoProjection));
        setPrivateField(
                parametrosDemandPlanningProjectionFactory,
                "parametrosDemandPlanNivelClusterRepository",
                getParametrosDemandPlanNivelClusterRepositoryProxy(parametrosDemandPlanNivelClusterList));

        return parametrosDemandPlanningProjectionFactory;

    }

    private static ParametrosDemandPlanNivelClusterRepository getParametrosDemandPlanNivelClusterRepositoryProxy(
            List<DemandPlanClusterParameters> parametrosDemandPlanNivelClusterList) {

        return (ParametrosDemandPlanNivelClusterRepository) Proxy.newProxyInstance(
                ParametrosDemandPlanNivelClusterRepository.class.getClassLoader(),
                new Class<?>[]{ParametrosDemandPlanNivelClusterRepository.class},
                (proxy, method, args) -> {

                    if (method.getDeclaringClass().equals(Object.class)) {
                        return switch (method.getName()) {
                            case "toString" -> "ParametrosDemandPlanNivelClusterRepositoryProxy";
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> throw new AssertionError("Metodo Object inesperado: " + method.getName());
                        };
                    }
                    if ("findByPerfilExecucaoDemandPlanId".equals(method.getName())) {
                        return parametrosDemandPlanNivelClusterList;
                    }

                    throw new AssertionError("Metodo inesperado no teste: " + method.getName());

                });

    }

    private static DemandPlanClusterParameters getParametrosDemandPlanNivelCluster(
            DemandPlanningExecutionProfile perfilExecucaoDemandPlan,
            Long clusterMateriaisDemandPlanningId,
            Long clusterLocationsId) {

        return new DemandPlanClusterParameters(
                new DemandPlanClusterParameters.ParametrosDemandPlanNivelClusterCompositeKey(
                        perfilExecucaoDemandPlan,
                        getClusterMateriaisDemandPlanning(clusterMateriaisDemandPlanningId),
                        getClusterLocations(clusterLocationsId)));

    }

    private static ClusterizacaoProjection getClusterizacaoProjection(
            List<ClusterLocations> clusterLocationsList,
            List<MaterialClusterDefinition> clusterMateriaisDemandPlanningList) throws Exception {

        CadastroEParametrosProjection cadastroEParametrosProjection = new CadastroEParametrosProjection();
        setPrivateField(cadastroEParametrosProjection, "parametrosGlobais", new GlobalParameters());
        ClusterizacaoProjection clusterizacaoProjection = new ClusterizacaoProjection(
                ClusteringProfile.ID_LEGADO, cadastroEParametrosProjection);
        setPrivateField(clusterizacaoProjection, "clusterLocationsList", clusterLocationsList);
        setPrivateField(
                clusterizacaoProjection,
                "clusterMateriaisList",
                clusterMateriaisDemandPlanningList);

        return clusterizacaoProjection;

    }

    private static ClusterLocations getClusterLocations(Long id) {

        ClusterLocations clusterLocations = new ClusterLocations();
        clusterLocations.setId(id);
        clusterLocations.setPerfilClusterizacao(new ClusteringProfile(ClusteringProfile.ID_LEGADO, null));
        return clusterLocations;

    }

    private static MaterialClusterDefinition getClusterMateriaisDemandPlanning(Long id) {

        MaterialClusterDefinition clusterMateriaisDemandPlanning =
                new MaterialClusterDefinition();
        clusterMateriaisDemandPlanning.setId(id);
        clusterMateriaisDemandPlanning.setPerfilClusterizacao(new ClusteringProfile(ClusteringProfile.ID_LEGADO, null));
        return clusterMateriaisDemandPlanning;

    }

    private static void setPrivateField(
            Object target,
            String fieldName,
            Object value) throws Exception {

        Class<?> type = target.getClass();
        while (java.util.Arrays.stream(type.getDeclaredFields()).noneMatch(candidate -> candidate.getName().equals(fieldName))) {
            type = type.getSuperclass();
        }
        Field field = type.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);

    }

    private static class TestClusterizacaoProjectionFactory extends ClusterizacaoProjectionFactory {

        private final ClusterizacaoProjection clusterizacaoProjection;

        private TestClusterizacaoProjectionFactory(ClusterizacaoProjection clusterizacaoProjection) {

            this.clusterizacaoProjection = clusterizacaoProjection;

        }

        @Override
        public ClusterizacaoProjection getClusterizacaoProjectionDeCache(String perfilClusterizacaoId) {

            return clusterizacaoProjection;

        }

    }

}
