package com.opsfactor.community.capability.configuration.user.projection;

import com.opsfactor.community.capability.configuration.user.domain.ConfiguredView;
import com.opsfactor.community.capability.configuration.user.domain.ConfiguredViewCharacteristicFilter;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.configuration.user.repository.ConfiguredViewRepository;
import jakarta.persistence.NoResultException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Optional;
import java.util.Set;

/**
 * Contrato Community da materializacao de views de Planning Book.
 *
 * <p>A configuracao persistida Community aceita filtros por ID e por atributos
 * publicos, mas nao agrupamentos, colunas dinamicas nem selecao livre de key
 * figures. A projection nasce no escopo material/location e restringe a
 * fotografia ja carregada, sem consultas entidade a entidade.</p>
 */
public class ConfiguredViewProjectionFactoryCommunityContractTest {

    @Test
    public void getConfiguredViewProjectionShouldStartWithMaterialLocationScopeCommunity() throws Exception {

        Material material = new Material("M1");
        Location location = new Location("L1");

        CadastroEParametrosProjection cadastroEParametrosProjection = new CadastroEParametrosProjection();
        setField(cadastroEParametrosProjection, "materialSet", Set.of(material));
        setField(cadastroEParametrosProjection, "locationSet", Set.of(location));

        ConfiguredView configuredView = new ConfiguredView(new ConfiguredView.ConfiguredViewCompositeKey(
                "admin",
                "Community view",
                ConfiguredView.TipoView.DEMANDPLANNINGBOOK));

        ConfiguredViewProjection configuredViewProjection =
                new ConfiguredViewProjectionFactory()
                        .getConfiguredViewProjection(configuredView, cadastroEParametrosProjection);

        Assertions.assertEquals(Set.of(material), configuredViewProjection.getMateriaisFiltrados());
        Assertions.assertEquals(Set.of(location), configuredViewProjection.getLocationsFiltradas());
        Assertions.assertEquals(1, configuredViewProjection.getPlanningBookDfuScopes().size());
        Assertions.assertEquals(
                Set.of(material),
                configuredViewProjection.getPlanningBookDfuScopes().iterator().next().getMateriais());
        Assertions.assertEquals(
                Set.of(location),
                configuredViewProjection.getPlanningBookDfuScopes().iterator().next().getLocations());

    }

    @Test
    public void getConfiguredViewProjectionShouldApplyPersistedMaterialAndLocationIdFiltersCommunity() throws Exception {

        Material materialMantido = new Material("M1");
        Material materialRemovido = new Material("M2");
        Location locationMantida = new Location("L1");
        Location locationRemovida = new Location("L2");
        CadastroEParametrosProjection cadastroEParametrosProjection = getCadastroEParametrosProjection(
                Set.of(materialMantido, materialRemovido),
                Set.of(locationMantida, locationRemovida));

        ConfiguredView configuredView = getConfiguredViewValida();
        configuredView.setMaterialIdFilterSet(Set.of("M1"));
        configuredView.setLocationIdFilterSet(Set.of("L1"));

        ConfiguredViewProjection configuredViewProjection =
                new ConfiguredViewProjectionFactory().getConfiguredViewProjection(
                        configuredView,
                        cadastroEParametrosProjection);

        Assertions.assertEquals(Set.of(materialMantido), configuredViewProjection.getMateriaisFiltrados());
        Assertions.assertEquals(Set.of(locationMantida), configuredViewProjection.getLocationsFiltradas());
        Assertions.assertEquals(
                Set.of(materialMantido),
                configuredViewProjection.getPlanningBookDfuScopes().iterator().next().getMateriais());
        Assertions.assertEquals(
                Set.of(locationMantida),
                configuredViewProjection.getPlanningBookDfuScopes().iterator().next().getLocations());

    }

    @Test
    public void getConfiguredViewProjectionShouldApplyPublicLocationAttributeFiltersCommunity() throws Exception {

        Material material = new Material("M1");
        Location locationBrazil = new Location("L-BR");
        locationBrazil.setPais("Brazil");
        Location locationChile = new Location("L-CL");
        locationChile.setPais("Chile");
        CadastroEParametrosProjection cadastroEParametrosProjection = getCadastroEParametrosProjection(
                Set.of(material),
                Set.of(locationBrazil, locationChile));

        ConfiguredView configuredView = getConfiguredViewValida();
        configuredView.setLocationCharacteristicFilterSet(Set.of(
                new ConfiguredViewCharacteristicFilter("COUNTRY", "Brazil")));

        ConfiguredViewProjection configuredViewProjection =
                new ConfiguredViewProjectionFactory().getConfiguredViewProjection(
                        configuredView,
                        cadastroEParametrosProjection);

        Assertions.assertEquals(
                Set.of(locationBrazil),
                configuredViewProjection.getLocationsFiltradas());
        Assertions.assertEquals(
                Set.of(locationBrazil),
                configuredViewProjection.getPlanningBookDfuScopes().iterator().next().getLocations());

    }

    @Test
    public void getConfiguredViewProjectionShouldReflectAdHocDfuFiltersInTechnicalGroupsCommunity() throws Exception {

        Material materialMantido = new Material("M1");
        Material materialFiltrado = new Material("M2");
        Location locationMantida = new Location("L1");
        Location locationFiltrada = new Location("L2");

        CadastroEParametrosProjection cadastroEParametrosProjection = new CadastroEParametrosProjection();
        setField(cadastroEParametrosProjection, "materialSet", Set.of(materialMantido, materialFiltrado));
        setField(cadastroEParametrosProjection, "locationSet", Set.of(locationMantida, locationFiltrada));

        ConfiguredView configuredView = new ConfiguredView(new ConfiguredView.ConfiguredViewCompositeKey(
                "admin",
                "Ad-hoc DFU filter",
                ConfiguredView.TipoView.DEMANDPLANNINGBOOK));

        ConfiguredViewProjection configuredViewProjection =
                new ConfiguredViewProjectionFactory()
                        .getConfiguredViewProjection(
                                configuredView,
                                cadastroEParametrosProjection,
                                (material, location) -> material.equals(materialMantido) && location.equals(locationMantida));

        /*
         * Filtros ad-hoc Community, como esconder DFUs sem historico, precisam
         * reduzir tanto a DFUProjection quanto o escopo material/location usado
         * em seguida pelo Planning Book. Caso contrario a view poderia montar
         * linhas para materiais/locations ja removidos do escopo.
         */
        Assertions.assertEquals(Set.of(materialMantido), configuredViewProjection.getMateriaisFiltrados());
        Assertions.assertEquals(Set.of(locationMantida), configuredViewProjection.getLocationsFiltradas());
        Assertions.assertEquals(1, configuredViewProjection.getPlanningBookDfuScopes().size());
        Assertions.assertEquals(
                Set.of(materialMantido),
                configuredViewProjection.getPlanningBookDfuScopes().iterator().next().getMateriais());
        Assertions.assertEquals(
                Set.of(locationMantida),
                configuredViewProjection.getPlanningBookDfuScopes().iterator().next().getLocations());

    }

    @Test
    public void getConfiguredViewProjectionShouldRejectBrokenInputsBeforeDfuProjection() throws Exception {

        ConfiguredViewProjectionFactory configuredViewProjectionFactory =
                new ConfiguredViewProjectionFactory();
        CadastroEParametrosProjection cadastroEParametrosProjection = new CadastroEParametrosProjection();
        setField(cadastroEParametrosProjection, "materialSet", Set.of(new Material("M1")));
        setField(cadastroEParametrosProjection, "locationSet", Set.of(new Location("L1")));

        /*
         * A montagem direta e usada por services que ja carregaram a entidade.
         * Entidade nula, chave incompleta ou projection estrutural quebrada
         * devem falhar antes de acessar tipo da view, materiais ativos ou
         * locations ativas.
         */
        IllegalArgumentException viewAusenteException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        null,
                        cadastroEParametrosProjection));
        IllegalArgumentException chaveAusenteException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        new ConfiguredView(),
                        cadastroEParametrosProjection));
        IllegalArgumentException projectionAusenteException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        null));

        Assertions.assertEquals(
                "Configured view is required for Planning Book projection.",
                viewAusenteException.getMessage());
        Assertions.assertEquals(
                "Configured view primary key is required for Planning Book projection.",
                chaveAusenteException.getMessage());
        Assertions.assertEquals(
                "Cluster and parameters projection is required for Planning Book projection.",
                projectionAusenteException.getMessage());

    }

    @Test
    public void getConfiguredViewProjectionShouldRejectBrokenMaterialLocationSnapshotsBeforeDfuProjection() throws Exception {

        ConfiguredViewProjectionFactory configuredViewProjectionFactory =
                new ConfiguredViewProjectionFactory();
        CadastroEParametrosProjection cadastroEParametrosProjectionSemMateriais =
                new CadastroEParametrosProjection();
        CadastroEParametrosProjection cadastroEParametrosProjectionSemLocations =
                new CadastroEParametrosProjection();
        setField(cadastroEParametrosProjectionSemLocations, "materialSet", Set.of(new Material("M1")));

        IllegalArgumentException materiaisAusentesException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        cadastroEParametrosProjectionSemMateriais));
        IllegalArgumentException locationsAusentesException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        cadastroEParametrosProjectionSemLocations));

        Assertions.assertEquals(
                "Material snapshot is required in cluster and parameters projection for Planning Book projection.",
                materiaisAusentesException.getMessage());
        Assertions.assertEquals(
                "Location snapshot is required in cluster and parameters projection for Planning Book projection.",
                locationsAusentesException.getMessage());

    }

    @Test
    public void getConfiguredViewProjectionShouldRejectBrokenMaterialLocationItemsBeforeActiveFilters() throws Exception {

        ConfiguredViewProjectionFactory configuredViewProjectionFactory =
                new ConfiguredViewProjectionFactory();

        Set<Material> materialSetComItemNulo = new HashSet<>();
        materialSetComItemNulo.add(null);
        CadastroEParametrosProjection projectionComMaterialNulo = getCadastroEParametrosProjection(
                materialSetComItemNulo,
                Set.of(new Location("L1", "Location 1")));

        IllegalArgumentException materialNuloException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        projectionComMaterialNulo));
        Assertions.assertEquals(
                "Material at index 0 is required in cluster and parameters projection for Planning Book projection.",
                materialNuloException.getMessage());

        CadastroEParametrosProjection projectionComMaterialSemId = getCadastroEParametrosProjection(
                Set.of(new Material(" ")),
                Set.of(new Location("L1", "Location 1")));
        IllegalArgumentException materialSemIdException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        projectionComMaterialSemId));
        Assertions.assertEquals(
                "Material id is required in cluster and parameters projection for Planning Book projection.",
                materialSemIdException.getMessage());

        Set<Material> materialSetComDuplicidade = Collections.newSetFromMap(new IdentityHashMap<>());
        materialSetComDuplicidade.add(new Material("M1"));
        materialSetComDuplicidade.add(new Material("M1"));
        CadastroEParametrosProjection projectionComMaterialDuplicado = getCadastroEParametrosProjection(
                materialSetComDuplicidade,
                Set.of(new Location("L1", "Location 1")));
        IllegalArgumentException materialDuplicadoException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        projectionComMaterialDuplicado));
        Assertions.assertEquals(
                "Duplicate material id M1 found in cluster and parameters projection for Planning Book projection.",
                materialDuplicadoException.getMessage());

        Set<Location> locationSetComItemNulo = new HashSet<>();
        locationSetComItemNulo.add(null);
        CadastroEParametrosProjection projectionComLocationNula = getCadastroEParametrosProjection(
                Set.of(new Material("M1")),
                locationSetComItemNulo);
        IllegalArgumentException locationNulaException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        projectionComLocationNula));
        Assertions.assertEquals(
                "Location at index 0 is required in cluster and parameters projection for Planning Book projection.",
                locationNulaException.getMessage());

        CadastroEParametrosProjection projectionComLocationSemId = getCadastroEParametrosProjection(
                Set.of(new Material("M1")),
                Set.of(new Location(" ", "Location 1")));
        IllegalArgumentException locationSemIdException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        projectionComLocationSemId));
        Assertions.assertEquals(
                "Location id is required in cluster and parameters projection for Planning Book projection.",
                locationSemIdException.getMessage());

        Set<Location> locationSetComDuplicidade = Collections.newSetFromMap(new IdentityHashMap<>());
        locationSetComDuplicidade.add(new Location("L1", "Location 1"));
        locationSetComDuplicidade.add(new Location("L1", "Location 1"));
        CadastroEParametrosProjection projectionComLocationDuplicada = getCadastroEParametrosProjection(
                Set.of(new Material("M1")),
                locationSetComDuplicidade);
        IllegalArgumentException locationDuplicadaException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        getConfiguredViewValida(),
                        projectionComLocationDuplicada));
        Assertions.assertEquals(
                "Duplicate location id L1 found in cluster and parameters projection for Planning Book projection.",
                locationDuplicadaException.getMessage());

    }

    @Test
    public void getConfiguredViewProjectionShouldRejectNullRepositoryOptionalBeforeProjection() throws Exception {

        ConfiguredViewProjectionFactory configuredViewProjectionFactory =
                new ConfiguredViewProjectionFactory();
        setField(
                configuredViewProjectionFactory,
                "configuredViewRepository",
                getConfiguredViewRepositoryComOptional(null));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        "admin",
                        "Community view",
                        ConfiguredView.TipoView.DEMANDPLANNINGBOOK,
                        new CadastroEParametrosProjection()));

        Assertions.assertEquals(
                "Configured View repository returned null Optional for user admin, view Community view and type DEMANDPLANNINGBOOK.",
                illegalStateException.getMessage());

    }

    @Test
    public void getConfiguredViewProjectionShouldPreserveMissingViewAsFunctionalNoResult() throws Exception {

        ConfiguredViewProjectionFactory configuredViewProjectionFactory =
                new ConfiguredViewProjectionFactory();
        setField(
                configuredViewProjectionFactory,
                "configuredViewRepository",
                getConfiguredViewRepositoryComOptional(Optional.empty()));

        NoResultException noResultException = Assertions.assertThrows(
                NoResultException.class,
                () -> configuredViewProjectionFactory.getConfiguredViewProjection(
                        "admin",
                        "Missing view",
                        ConfiguredView.TipoView.SUPPLYPLANNINGBOOK,
                        new CadastroEParametrosProjection()));

        Assertions.assertEquals(
                "No configured view found for user admin, view Missing view for SUPPLYPLANNINGBOOK",
                noResultException.getMessage());

    }

    private CadastroEParametrosProjection getCadastroEParametrosProjection(
            Set<Material> materialSet,
            Set<Location> locationSet) throws Exception {

        CadastroEParametrosProjection cadastroEParametrosProjection = new CadastroEParametrosProjection();
        setField(cadastroEParametrosProjection, "materialSet", materialSet);
        setField(cadastroEParametrosProjection, "locationSet", locationSet);
        return cadastroEParametrosProjection;

    }

    private ConfiguredView getConfiguredViewValida() {

        return new ConfiguredView(new ConfiguredView.ConfiguredViewCompositeKey(
                "admin",
                "Community view",
                ConfiguredView.TipoView.DEMANDPLANNINGBOOK));

    }

    private ConfiguredViewRepository getConfiguredViewRepositoryComOptional(
            Optional<ConfiguredView> configuredViewOptional) {

        return (ConfiguredViewRepository) Proxy.newProxyInstance(
                ConfiguredViewRepository.class.getClassLoader(),
                new Class<?>[]{ConfiguredViewRepository.class},
                (proxy, method, args) -> {
                    if ("findByConfiguredViewCompositeKeyUserIdAndConfiguredViewCompositeKeyNomeViewAndConfiguredViewCompositeKeyTipoView".equals(method.getName())) {
                        return configuredViewOptional;
                    }
                    if ("toString".equals(method.getName())) {
                        return "ConfiguredViewRepository para teste de projection factory Community";
                    }
                    throw new UnsupportedOperationException(
                            "Metodo nao esperado no proxy de teste: " + method.getName());
                });

    }

    private void setField(Object target, String fieldName, Object value) throws Exception {

        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);

    }

}
