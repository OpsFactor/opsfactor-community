package com.opsfactor.community.capability.masterdata.network.supplynetwork.projection;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLane;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLaneMaterial;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.MultiOutputBillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterialsOutput;
import com.opsfactor.community.capability.masterdata.production.operation.domain.RoutingOperation;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.production.routing.domain.MultiMaterialRouting;
import com.opsfactor.community.capability.masterdata.production.routing.domain.RoutingOutputMaterial;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjectionFactory;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjectionFactory;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.LinhaTransporteRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.repository.ListaTecnicaMultiploRepository;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.repository.ListaTecnicaRepository;
import com.opsfactor.community.capability.masterdata.production.productionresource.repository.RecursoProdutivoRepository;
import com.opsfactor.community.capability.masterdata.production.routing.repository.RoteiroMultiploRepository;
import com.opsfactor.community.capability.masterdata.production.routing.repository.RoteiroRepository;
import com.opsfactor.community.capability.masterdata.production.productionversion.repository.VersaoProducaoRepository;
import com.opsfactor.community.capability.masterdata.production.productionversion.service.VersaoProducaoService;
import jakarta.annotation.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Contrato Community da projection de malha produtiva.
 *
 * <p>O Community usa apenas versoes de producao simples. A projection precisa
 * localizar a combinacao roteiro/lista tecnica coerente sem depender de
 * parallel routing/output Enterprise e deve falhar cedo quando roteiro e BOM
 * apontam para locations ou materiais diferentes.</p>
 */
class SupplyNetworkProjectionCommunityContractTest {

    @Test
    void getPrioritaryProductionVersionShouldAcceptCompatibleRoutingAndBom() {

        Location location = new Location("PLANT");
        Material material = new Material("FG");
        Routing roteiro = getRoteiro("ROUTING", location, material);
        BillOfMaterials listaTecnica = getListaTecnica("BOM", location, material);
        ProductionVersion versaoProducao =
                new ProductionVersion("PV", location, 1, roteiro, listaTecnica);
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjection(location, material, versaoProducao);

        Optional<ProductionVersion> optionalVersaoProducao =
                supplyNetworkProjection.getVersaoProducaoViavelPrioritaria(
                        roteiro,
                        listaTecnica,
                        false,
                        null);

        Assertions.assertTrue(optionalVersaoProducao.isPresent());
        Assertions.assertSame(versaoProducao, optionalVersaoProducao.get());

    }

    @Test
    void getProductionVersionFromIdShouldMatchByValue() {

        Location location = new Location("PLANT");
        Material material = new Material("FG");
        ProductionVersion versaoProducao =
                new ProductionVersion(
                        "PV-1000",
                        location,
                        1,
                        getRoteiro("ROUTING", location, material),
                        getListaTecnica("BOM", location, material));
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjection(location, material, versaoProducao);
        String versaoProducaoIdPayload = new String("PV-1000");
        Assertions.assertNotSame(
                versaoProducao.getId(),
                versaoProducaoIdPayload);

        Optional<ProductionVersion> optionalVersaoProducao =
                supplyNetworkProjection.getVersaoProducaoFromId(
                        versaoProducaoIdPayload,
                        false);

        Assertions.assertTrue(optionalVersaoProducao.isPresent());
        Assertions.assertSame(versaoProducao, optionalVersaoProducao.get());

    }

    @Test
    void getPrioritaryProductionVersionShouldRejectRoutingAndBomWithDifferentLocation() {

        Material material = new Material("FG");
        Routing roteiro = getRoteiro("ROUTING", new Location("PLANT_A"), material);
        BillOfMaterials listaTecnica = getListaTecnica("BOM", new Location("PLANT_B"), material);
        SupplyNetworkProjection supplyNetworkProjection = new SupplyNetworkProjection();

        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> supplyNetworkProjection.getVersaoProducaoViavelPrioritaria(
                        roteiro,
                        listaTecnica,
                        false,
                        null));

        Assertions.assertTrue(illegalArgumentException.getMessage().contains(
                "SupplyNetworkProjection requires routing and BOM to share the same location"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("routing ROUTING uses location PLANT_A"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("BOM BOM uses location PLANT_B"));

    }

    @Test
    void getPrioritaryProductionVersionShouldRejectRoutingAndBomWithDifferentOutputMaterial() {

        Location location = new Location("PLANT");
        Routing roteiro = getRoteiro("ROUTING", location, new Material("FG_A"));
        BillOfMaterials listaTecnica = getListaTecnica("BOM", location, new Material("FG_B"));
        SupplyNetworkProjection supplyNetworkProjection = new SupplyNetworkProjection();

        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> supplyNetworkProjection.getVersaoProducaoViavelPrioritaria(
                        roteiro,
                        listaTecnica,
                        false,
                        null));

        Assertions.assertTrue(illegalArgumentException.getMessage().contains(
                "SupplyNetworkProjection requires routing and BOM to share the same output material"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("routing ROUTING outputs material FG_A"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("BOM BOM outputs material FG_B"));

    }

    @Test
    void getPrioritarySimpleViableProductionVersionShouldRejectRoutingAndBomWithDifferentLocation() {

        Material material = new Material("FG");
        Routing roteiro = getRoteiro("ROUTING", new Location("PLANT_A"), material);
        BillOfMaterials listaTecnica = getListaTecnica("BOM", new Location("PLANT_B"), material);
        SupplyNetworkProjection supplyNetworkProjection = new SupplyNetworkProjection();

        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> supplyNetworkProjection.getVersaoProducaoViavelPrioritaria(
                        roteiro,
                        listaTecnica));

        Assertions.assertTrue(illegalArgumentException.getMessage().contains(
                "SupplyNetworkProjection requires routing and BOM to share the same location"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("routing ROUTING uses location PLANT_A"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("BOM BOM uses location PLANT_B"));

    }

    @Test
    void getPrioritarySimpleProductionVersionShouldRejectRoutingAndBomWithDifferentOutputMaterial() {

        Location location = new Location("PLANT");
        Routing roteiro = getRoteiro("ROUTING", location, new Material("FG_A"));
        BillOfMaterials listaTecnica = getListaTecnica("BOM", location, new Material("FG_B"));
        SupplyNetworkProjection supplyNetworkProjection = new SupplyNetworkProjection();

        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> supplyNetworkProjection.getVersaoProducaoPrioritaria(
                        roteiro,
                        listaTecnica));

        Assertions.assertTrue(illegalArgumentException.getMessage().contains(
                "SupplyNetworkProjection requires routing and BOM to share the same output material"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("routing ROUTING outputs material FG_A"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("BOM BOM outputs material FG_B"));

    }

    @Test
    void getTransportationParametersShouldRejectNegativeMaterialLeadTimeOverride() {

        SupplyNetworkVersion versaoMalha =
                new SupplyNetworkVersion("NETWORK");
        Location locationOrigem =
                new Location("ORIGIN");
        Location locationDestino =
                new Location("DEST");
        Material material =
                new Material("MAT");
        TransportationLane linhaTransporte =
                new TransportationLane(
                        new TransportationLane.LinhaTransporteCompositeKey(
                                versaoMalha,
                                locationOrigem,
                                locationDestino));
        TransportationLaneMaterial linhaTransporteProduto =
                new TransportationLaneMaterial(
                        new TransportationLaneMaterial.LinhaTransporteProdutoCompositeKey(
                                linhaTransporte,
                                material));
        linhaTransporteProduto.setLeadTimeDias(-1);
        linhaTransporteProduto.setUnidadeMedidaLoteMinimoMultiploTransporte(new UnitOfMeasure("PL"));

        SupplyNetworkProjection supplyNetworkProjection =
                new SupplyNetworkProjection();
        supplyNetworkProjection.mapaLinhaTransporteProdutoPorLinhaTransporteEProduto = new HashMap<>();
        supplyNetworkProjection.mapaLinhaTransporteProdutoPorLinhaTransporteEProduto
                .computeIfAbsent(versaoMalha, ignored -> new HashMap<>())
                .computeIfAbsent(linhaTransporte, ignored -> new HashMap<>())
                .put(material, linhaTransporteProduto);

        /*
         * A projection deve chamar o getter efetivo do override por material, e
         * nao o valor cadastrado bruto, para nao reintroduzir o Math.max(0, ...)
         * que a entidade deixou de aceitar.
         */
        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjection.getParametrosLinhaTransporte(
                        linhaTransporte,
                        material,
                        null));

        Assertions.assertEquals(
                "Transportation line material lead time days must be non-negative for ORIGIN -> DEST / material MAT: -1.",
                illegalStateException.getMessage());

    }

    @Test
    void defaultRawMaterialOriginLeadTimeShouldRejectNonFiniteValue() {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                new SupplyNetworkProjectionFactory();
        SupplyNetworkVersion versaoMalha =
                new SupplyNetworkVersion("NETWORK");
        versaoMalha.setLeadTimeDiasLocationOrigemPadraoMateriasPrimas(Double.NaN);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> ReflectionTestUtils.invokeMethod(
                        supplyNetworkProjectionFactory,
                        "getLeadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas",
                        versaoMalha));

        Assertions.assertEquals(
                "Default raw material source lead time must be finite and non-negative for network version NETWORK: NaN.",
                illegalStateException.getMessage());

    }

    @Test
    void defaultRawMaterialOriginLeadTimeShouldDeclareNullableAbsenceContract() throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                new SupplyNetworkProjectionFactory();
        SupplyNetworkVersion versaoMalha =
                new SupplyNetworkVersion("NETWORK");
        Method method = SupplyNetworkProjectionFactory.class.getDeclaredMethod(
                "getLeadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas",
                SupplyNetworkVersion.class);

        Assertions.assertTrue(
                method.isAnnotationPresent(Nullable.class),
                "Lead time padrao de materias-primas deve declarar @Nullable quando nao cadastrado.");
        Assertions.assertNull(
                ReflectionTestUtils.invokeMethod(
                        supplyNetworkProjectionFactory,
                        "getLeadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas",
                        versaoMalha));

    }

    @Test
    void populateTransportationLinesShouldRejectDuplicatedTransportationLaneBeforeIndexing() throws Exception {

        SupplyNetworkVersion versaoMalha =
                new SupplyNetworkVersion("NETWORK");
        Location locationOrigem =
                new Location("ORIGIN");
        Location locationDestino =
                new Location("DEST");
        List<TransportationLane> linhaTransporteList = List.of(
                new TransportationLane(
                        new TransportationLane.LinhaTransporteCompositeKey(
                                versaoMalha,
                                locationOrigem,
                                locationDestino)),
                new TransportationLane(
                        new TransportationLane.LinhaTransporteCompositeKey(
                                versaoMalha,
                                locationOrigem,
                                locationDestino)));

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                new SupplyNetworkProjectionFactory();
        LinhaTransporteRepository linhaTransporteRepository =
                Mockito.mock(LinhaTransporteRepository.class);
        Mockito.when(
                        linhaTransporteRepository.findByLinhaTransporteCompositeKeyVersaoAndLinhaTransporteCompositeKeyLocationOrigemInAndLinhaTransporteCompositeKeyLocationDestinoIn(
                                Mockito.any(SupplyNetworkVersion.class),
                                Mockito.anyCollection(),
                                Mockito.anyCollection()))
                .thenReturn(linhaTransporteList);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "linhaTransporteRepository",
                linhaTransporteRepository);

        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(locationOrigem, new Material("MAT"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComLinhasTransporte(
                        supplyNetworkProjection,
                        versaoMalha));

        Assertions.assertEquals(
                "Transportation line repository returned duplicate transportation line for network version NETWORK, origin ORIGIN and destination DEST for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectResourceWithoutIdBeforeIndexing() throws Exception {

        RecursoProdutivoRepository recursoProdutivoRepository =
                Mockito.mock(RecursoProdutivoRepository.class);
        Mockito.when(recursoProdutivoRepository.customFindByLocationIn(Mockito.anyCollection()))
                .thenReturn(List.of(new ProductionResource()));
        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                new SupplyNetworkProjectionFactory();
        setPrivateField(
                supplyNetworkProjectionFactory,
                "recursoProdutivoRepository",
                recursoProdutivoRepository);

        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(new Location("PLANT"), new Material("FG"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "Production resource repository returned production resource without id at index 0 for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectDuplicatedResourceIdBeforeIndexing() throws Exception {

        List<ProductionResource> recursoProdutivoList = List.of(
                ProductionResource.builder().id("RES").build(),
                ProductionResource.builder().id("RES").build());

        RecursoProdutivoRepository recursoProdutivoRepository =
                Mockito.mock(RecursoProdutivoRepository.class);
        Mockito.when(recursoProdutivoRepository.customFindByLocationIn(Mockito.anyCollection()))
                .thenReturn(recursoProdutivoList);
        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                new SupplyNetworkProjectionFactory();
        setPrivateField(
                supplyNetworkProjectionFactory,
                "recursoProdutivoRepository",
                recursoProdutivoRepository);

        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(new Location("PLANT"), new Material("FG"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "Production resource repository returned duplicate production resource id RES for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectBomWithoutIdBeforeIndexing() throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComDadosMestresProducao(
                        List.of(),
                        List.of(getListaTecnica(
                                null,
                                new Location("PLANT"),
                                new Material("FG"))),
                        List.of());
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(new Location("PLANT"), new Material("FG"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "BOM repository returned bill of materials without id at index 0 for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectDuplicatedBomIdBeforeIndexing() throws Exception {

        List<BillOfMaterials> listaTecnicaList = List.of(
                getListaTecnica("BOM", new Location("PLANT"), new Material("FG")),
                getListaTecnica("BOM", new Location("PLANT"), new Material("FG")));
        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComDadosMestresProducao(
                        List.of(),
                        listaTecnicaList,
                        List.of());
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(new Location("PLANT"), new Material("FG"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "BOM repository returned duplicate bill of materials id BOM for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectRoutingWithoutIdBeforeIndexing() throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComDadosMestresProducao(
                        List.of(),
                        List.of(),
                        List.of(getRoteiro(
                                null,
                                new Location("PLANT"),
                                new Material("FG"))));
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(new Location("PLANT"), new Material("FG"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "Routing repository returned routing without id at index 0 for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectDuplicatedRoutingIdBeforeIndexing() throws Exception {

        List<Routing> roteiroList = List.of(
                getRoteiro("ROUTING", new Location("PLANT"), new Material("FG")),
                getRoteiro("ROUTING", new Location("PLANT"), new Material("FG")));
        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComDadosMestresProducao(
                        List.of(),
                        List.of(),
                        roteiroList);
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(new Location("PLANT"), new Material("FG"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "Routing repository returned duplicate routing id ROUTING for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectSimpleProductionVersionWithoutIdBeforeIndexing() throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComVersoesProducao(
                        List.of(new ProductionVersion(
                                null,
                                new Location("PLANT"),
                                1,
                                getRoteiro("ROUTING", new Location("PLANT"), new Material("FG")),
                                getListaTecnica("BOM", new Location("PLANT"), new Material("FG")))));
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(new Location("PLANT"), new Material("FG"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "Production version repository returned production version without id at index 0 for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void populateProductionMasterDataShouldRejectDuplicatedSimpleProductionVersionIdBeforeIndexing()
            throws Exception {

        Location location = new Location("PLANT");
        Material material = new Material("FG");
        List<ProductionVersion> versaoProducaoList = List.of(
                new ProductionVersion(
                        "PV",
                        location,
                        1,
                        getRoteiro("ROUTING-1", location, material),
                        getListaTecnica("BOM-1", location, material)),
                new ProductionVersion(
                        "PV",
                        location,
                        2,
                        getRoteiro("ROUTING-2", location, material),
                        getListaTecnica("BOM-2", location, material)));
        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComVersoesProducao(
                        versaoProducaoList);
        SupplyNetworkProjection supplyNetworkProjection =
                getSupplyNetworkProjectionComCluster(location, material);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyNetworkProjectionFactory.populaSupplyNetworkProjectionComDadosMestresProducao(
                        supplyNetworkProjection));

        Assertions.assertEquals(
                "Production version repository returned duplicate production version id PV for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    /**
     * A produção múltipla com saída inativa precisa permanecer diagnosticável:
     * remove-se sua viabilidade, nunca o cadastro que explica o bloqueio. A
     * variante ativa prova que a mudança não desabilita produção válida.
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void populateProductionMasterDataShouldRetainMultipleVersionWithInactiveCoOutput(
            boolean coOutputActive) throws Exception {

        Location location = new Location("PLANT");
        Material demandedMaterial = new Material("DEMANDED_OUTPUT");
        Material coOutput = new Material("CO_OUTPUT");
        coOutput.setAtivo(coOutputActive);
        ProductionResource resource = ProductionResource.builder()
                .id("RESOURCE").location(location).ativo(true).build();

        MultiMaterialRouting routing = new MultiMaterialRouting();
        routing.setId("MULTIPLE_ROUTING");
        routing.setLocation(location);
        routing.setRoteiroMultiploMaterialSet(Set.of(
                new RoutingOutputMaterial(routing, demandedMaterial),
                new RoutingOutputMaterial(routing, coOutput)));
        RoutingOperation operation = new RoutingOperation(
                new RoutingOperation.OperacaoRoteiroCompositeKey(1, routing));
        operation.setRecursoProdutivo(resource);
        routing.setOperacaoRoteiroSet(Set.of(operation));

        MultiOutputBillOfMaterials bom = new MultiOutputBillOfMaterials();
        bom.setId("MULTIPLE_BOM");
        bom.setLocation(location);
        BillOfMaterialsOutput demandedOutput = new BillOfMaterialsOutput(bom, demandedMaterial);
        demandedOutput.setQuantidadeBase(1d);
        BillOfMaterialsOutput secondaryOutput = new BillOfMaterialsOutput(bom, coOutput);
        secondaryOutput.setQuantidadeBase(1d);
        bom.setListaTecnicaMultiploOutputSet(Set.of(demandedOutput, secondaryOutput));
        ProductionVersion productionVersion = new ProductionVersion(
                "MULTIPLE_VERSION", location, 1, routing, bom);

        SupplyNetworkProjectionFactory factory = getSupplyNetworkProjectionFactoryComDadosMestresProducao(
                List.of(resource), List.of(bom), List.of(routing));
        VersaoProducaoRepository productionVersionRepository = Mockito.mock(VersaoProducaoRepository.class);
        Mockito.when(productionVersionRepository.customFindAllByLocationIn(Mockito.anyCollection()))
                .thenReturn(List.of(productionVersion));
        setPrivateField(factory, "versaoProducaoRepository", productionVersionRepository);
        SupplyNetworkProjection projection = new SupplyNetworkProjection();
        projection.cadastroEParametrosProjection = new TestCadastroEParametrosProjection(
                Set.of(location), coOutputActive ? Set.of(demandedMaterial, coOutput) : Set.of(demandedMaterial));

        // Invoca a montagem real; somente o acesso aos repositories é substituído.
        factory.populaSupplyNetworkProjectionComDadosMestresProducao(projection);

        Assertions.assertSame(routing, projection.getRoteiroFromId(routing.getId()).orElseThrow());
        Assertions.assertSame(bom, projection.getListaTecnicaFromId(bom.getId()).orElseThrow());
        Assertions.assertSame(productionVersion,
                projection.getVersaoProducaoFromId(productionVersion.getId(), true).orElseThrow());
        Assertions.assertEquals(Set.of(productionVersion),
                projection.getTodasVersoesProducao(location, demandedMaterial, true, null));
        Assertions.assertEquals(Set.of(productionVersion),
                projection.getTodasVersoesProducao(location, coOutput, true, null));
        Assertions.assertEquals(coOutputActive, projection.verificaSeRoteiroEViavel(routing));
        Assertions.assertEquals(coOutputActive, projection.verificaSeListaTecnicaEViavel(bom));
        Assertions.assertEquals(coOutputActive ? Set.of(productionVersion) : Set.of(),
                projection.getVersoesProducaoViaveis(location, true));

    }

    @Test
    void disabledProductionVersionCannotReturnAsAnAnonymousRoutingBillPair() throws Exception {

        Location plant = new Location("PLANT");
        Material output = new Material("ITEM");
        Routing routing = getRoteiro("R", plant, output);
        BillOfMaterials bill = getListaTecnica("B", plant, output);
        ProductionVersion version = new ProductionVersion("V", plant, 1, routing, bill);
        version.setAtivo(false);

        SupplyNetworkProjectionFactory factory = getSupplyNetworkProjectionFactoryComDadosMestresProducao(
                List.of(), List.of(bill), List.of(routing));
        VersaoProducaoRepository repository = Mockito.mock(VersaoProducaoRepository.class);
        Mockito.when(repository.customFindAllByLocationIn(Mockito.anyCollection())).thenReturn(List.of(version));
        setPrivateField(factory, "versaoProducaoRepository", repository);
        SupplyNetworkProjection network = getSupplyNetworkProjectionComCluster(plant, output);
        factory.populaSupplyNetworkProjectionComDadosMestresProducao(network);

        Assertions.assertTrue(network.verificaSeRoteiroEViavel(routing));
        Assertions.assertTrue(network.verificaSeListaTecnicaEViavel(bill));
        Assertions.assertEquals(Set.of(version), network.getTodasVersoesProducao(plant, output, true, null));
        Assertions.assertTrue(network.getVersoesProducaoViaveis(plant, true).isEmpty());

        // A second view can make the same raw version available without mutating it.
        SupplyNetworkProjection alternate = new SupplyNetworkProjection() {
            @Override
            public boolean isVersaoProducaoAtiva(ProductionVersion candidate) {

                return candidate == version;

            }
        };
        alternate.cadastroEParametrosProjection = network.cadastroEParametrosProjection;
        alternate.productionMasterDataProjection = network.getProductionMasterDataProjection();
        factory.populaSupplyNetworkProjectionComDadosMestresProducao(alternate);
        Assertions.assertEquals(Set.of(version), alternate.getVersoesProducaoViaveis(plant, true));
        Assertions.assertSame(network.getProductionMasterDataProjection(), alternate.getProductionMasterDataProjection());
        Assertions.assertFalse(version.getAtivo());
        Mockito.verify(repository, Mockito.times(1)).customFindAllByLocationIn(Mockito.anyCollection());

    }

    @Test
    void getCompleteCachedProjectionShouldRejectNetworkVersionWithoutIdBeforeIndexing() throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComVersoesMalha(List.of(new SupplyNetworkVersion()));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                supplyNetworkProjectionFactory::getSupplyNetworkProjectionCompletoDeCache);

        Assertions.assertEquals(
                "Network version repository returned network version without id at index 0 for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    @Test
    void getCompleteCachedProjectionShouldRejectDuplicatedNetworkVersionIdBeforeIndexing() throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComVersoesMalha(
                        List.of(new SupplyNetworkVersion("NETWORK"), new SupplyNetworkVersion("NETWORK")));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                supplyNetworkProjectionFactory::getSupplyNetworkProjectionCompletoDeCache);

        Assertions.assertEquals(
                "Network version repository returned duplicate network version id NETWORK for Supply Network Projection.",
                illegalStateException.getMessage());

    }

    private static SupplyNetworkProjection getSupplyNetworkProjection(
            Location location,
            Material material,
            ProductionVersion versaoProducao) {

        SupplyNetworkProjection supplyNetworkProjection = new SupplyNetworkProjection();
        supplyNetworkProjection.mapaRoteiros = Map.of(
                versaoProducao.getRoteiro().getId(),
                versaoProducao.getRoteiro());
        supplyNetworkProjection.mapaListasTecnicas = Map.of(
                versaoProducao.getListaTecnica().getId(),
                versaoProducao.getListaTecnica());
        supplyNetworkProjection.mapaVersaoProducaoPorId = Map.of(
                versaoProducao.getId(),
                versaoProducao);
        supplyNetworkProjection.mapaVersaoProducaoViavelSetPorLocationMaterial = new HashMap<>();
        supplyNetworkProjection.mapaVersaoProducaoViavelSetPorLocationMaterial
                .computeIfAbsent(location, ignored -> new HashMap<>())
                .put(material, Set.of(versaoProducao));

        return supplyNetworkProjection;

    }

    private static SupplyNetworkProjectionFactory getSupplyNetworkProjectionFactoryComDadosMestresProducao(
            List<ProductionResource> recursoProdutivoList,
            List<BillOfMaterials> listaTecnicaList,
            List<Routing> roteiroList) throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                new SupplyNetworkProjectionFactory();

        RecursoProdutivoRepository recursoProdutivoRepository =
                Mockito.mock(RecursoProdutivoRepository.class);
        Mockito.when(recursoProdutivoRepository.customFindByLocationIn(Mockito.anyCollection()))
                .thenReturn(recursoProdutivoList);
        ListaTecnicaRepository listaTecnicaRepository =
                Mockito.mock(ListaTecnicaRepository.class);
        Mockito.when(listaTecnicaRepository.customFindAllByLocationInFetchListaTecnicaComponente(
                        Mockito.anyCollection()))
                .thenReturn(listaTecnicaList);
        ListaTecnicaMultiploRepository listaTecnicaMultiploRepository =
                Mockito.mock(ListaTecnicaMultiploRepository.class);
        Mockito.when(listaTecnicaMultiploRepository.customFindAllByLocationInFetchOutputs(
                        Mockito.anyCollection()))
                .thenReturn(List.of());
        RoteiroMultiploRepository roteiroMultiploRepository =
                Mockito.mock(RoteiroMultiploRepository.class);
        Mockito.when(roteiroMultiploRepository.customFindAllByLocationInFetchMateriaisOutput(
                        Mockito.anyCollection()))
                .thenReturn(List.of());
        RoteiroRepository roteiroRepository =
                Mockito.mock(RoteiroRepository.class);
        Mockito.when(roteiroRepository.customFindAllByLocationInFetchOperacaoRoteiroSet(
                        Mockito.anyCollection()))
                .thenReturn(roteiroList);
        VersaoProducaoService versaoProducaoService =
                Mockito.mock(VersaoProducaoService.class);
        Mockito.when(versaoProducaoService.getOuPersisteVersaoProducaoInexistente())
                .thenReturn(criaVersaoProducaoSentinela());
        VersaoProducaoRepository versaoProducaoRepository =
                Mockito.mock(VersaoProducaoRepository.class);
        Mockito.when(versaoProducaoRepository.customFindAllByLocationIn(Mockito.anyCollection()))
                .thenReturn(List.of());

        setPrivateField(
                supplyNetworkProjectionFactory,
                "recursoProdutivoRepository",
                recursoProdutivoRepository);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "listaTecnicaRepository",
                listaTecnicaRepository);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "listaTecnicaMultiploRepository",
                listaTecnicaMultiploRepository);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "roteiroMultiploRepository",
                roteiroMultiploRepository);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "roteiroRepository",
                roteiroRepository);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "versaoProducaoService",
                versaoProducaoService);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "versaoProducaoRepository",
                versaoProducaoRepository);

        return supplyNetworkProjectionFactory;

    }

    private static SupplyNetworkProjectionFactory getSupplyNetworkProjectionFactoryComVersoesProducao(
            List<ProductionVersion> versaoProducaoList) throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                getSupplyNetworkProjectionFactoryComDadosMestresProducao(
                        List.of(),
                        List.of(),
                        List.of());

        VersaoProducaoService versaoProducaoService =
                Mockito.mock(VersaoProducaoService.class);
        Mockito.when(versaoProducaoService.getOuPersisteVersaoProducaoInexistente())
                .thenReturn(criaVersaoProducaoSentinela());
        VersaoProducaoRepository versaoProducaoRepository =
                Mockito.mock(VersaoProducaoRepository.class);
        Mockito.when(versaoProducaoRepository.customFindAllByLocationIn(
                        Mockito.anyCollection()))
                .thenReturn(versaoProducaoList);

        setPrivateField(
                supplyNetworkProjectionFactory,
                "versaoProducaoService",
                versaoProducaoService);
        setPrivateField(
                supplyNetworkProjectionFactory,
                "versaoProducaoRepository",
                versaoProducaoRepository);

        return supplyNetworkProjectionFactory;

    }

    private static ProductionVersion criaVersaoProducaoSentinela() {

        ProductionVersion versaoProducao = new ProductionVersion();
        versaoProducao.setId(ProductionVersion.ID_VERSAO_PRODUCAO_VAZIA);
        return versaoProducao;

    }

    private static SupplyNetworkProjectionFactory getSupplyNetworkProjectionFactoryComVersoesMalha(
            List<SupplyNetworkVersion> versaoMalhaList) throws Exception {

        SupplyNetworkProjectionFactory supplyNetworkProjectionFactory =
                new SupplyNetworkProjectionFactory();
        VersaoMalhaRepository versaoMalhaRepository =
                Mockito.mock(VersaoMalhaRepository.class);
        Mockito.when(versaoMalhaRepository.customFindAll())
                .thenReturn(versaoMalhaList);

        setPrivateField(
                supplyNetworkProjectionFactory,
                "unidadeMedidaProjectionFactory",
                new TestUnidadeMedidaProjectionFactory(getUnidadeMedidaProjectionComParametrosGlobais()));
        setPrivateField(
                supplyNetworkProjectionFactory,
                "cadastroEParametrosProjectionFactory",
                new TestCadastroEParametrosProjectionFactory(
                        new TestCadastroEParametrosProjection(Set.of(), Set.of())));
        setPrivateField(
                supplyNetworkProjectionFactory,
                "versaoMalhaRepository",
                versaoMalhaRepository);

        return supplyNetworkProjectionFactory;

    }

    private static SupplyNetworkProjection getSupplyNetworkProjectionComCluster(
            Location location,
            Material material) {

        SupplyNetworkProjection supplyNetworkProjection = new SupplyNetworkProjection();
        supplyNetworkProjection.cadastroEParametrosProjection =
                new TestCadastroEParametrosProjection(Set.of(location), Set.of(material));

        return supplyNetworkProjection;

    }

    private static Routing getRoteiro(String id, Location location, Material material) {

        Routing roteiro = new Routing();
        roteiro.setId(id);
        roteiro.setLocation(location);
        roteiro.setMaterialOutput(material);

        return roteiro;

    }

    private static BillOfMaterials getListaTecnica(String id, Location location, Material material) {

        BillOfMaterials listaTecnica = new BillOfMaterials();
        listaTecnica.setId(id);
        listaTecnica.setLocation(location);
        listaTecnica.setMaterialOutput(material);

        return listaTecnica;

    }

    private static UnidadeMedidaProjection getUnidadeMedidaProjectionComParametrosGlobais() {

        return new TestUnidadeMedidaProjection(new GlobalParameters());

    }

    private static void setPrivateField(
            Object target,
            String fieldName,
            Object value) throws Exception {

        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);

    }

    private static class TestUnidadeMedidaProjectionFactory extends UnidadeMedidaProjectionFactory {

        private final UnidadeMedidaProjection unidadeMedidaProjection;

        private TestUnidadeMedidaProjectionFactory(UnidadeMedidaProjection unidadeMedidaProjection) {

            this.unidadeMedidaProjection = unidadeMedidaProjection;

        }

        @Override
        public UnidadeMedidaProjection getUnidadeMedidaProjectionCompletoDeCache() {

            return unidadeMedidaProjection;

        }

    }

    private static class TestCadastroEParametrosProjectionFactory extends CadastroEParametrosProjectionFactory {

        private final CadastroEParametrosProjection cadastroEParametrosProjection;

        private TestCadastroEParametrosProjectionFactory(CadastroEParametrosProjection cadastroEParametrosProjection) {

            this.cadastroEParametrosProjection = cadastroEParametrosProjection;

        }

        @Override
        public CadastroEParametrosProjection getParametrosProjectionCompletoDeCache() {

            return cadastroEParametrosProjection;

        }

    }

    private static class TestCadastroEParametrosProjection extends CadastroEParametrosProjection {

        private final Set<Location> locationsAtivas;
        private final Set<Material> materiaisAtivos;

        private TestCadastroEParametrosProjection(
                Set<Location> locationsAtivas,
                Set<Material> materiaisAtivos) {

            this.locationsAtivas = locationsAtivas;
            this.materiaisAtivos = materiaisAtivos;

        }

        @Override
        public Set<Location> getLocationsAtivas() {

            return locationsAtivas;

        }

        @Override
        public Set<Material> getMateriaisAtivos() {

            return materiaisAtivos;

        }

        @Override
        public boolean isDfuAtiva(
                Material material,
                Location location) {

            return materiaisAtivos.contains(material) && locationsAtivas.contains(location);

        }

        @Override
        public GlobalParameters getParametrosGlobais() {

            return new GlobalParameters();

        }

    }

    private static class TestUnidadeMedidaProjection extends UnidadeMedidaProjection {

        private TestUnidadeMedidaProjection(GlobalParameters parametrosGlobais) {

            this.parametrosGlobais = parametrosGlobais;

        }

    }

}
