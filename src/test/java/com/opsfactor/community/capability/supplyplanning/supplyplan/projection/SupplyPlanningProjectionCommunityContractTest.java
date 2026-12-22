package com.opsfactor.community.capability.supplyplanning.supplyplan.projection;

import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.supplyplanning.productionplan.domain.ProductionPlanItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.MaterialProjectionCompleto;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Contratos Community da projection em memoria do Supply Planning.
 *
 * <p>A projection indexa linhas por versoes reais de producao. A sentinela
 * a versão sentinela pode existir em cadastros operacionais, mas não
 * deve ser usada como chave dos mapas de production plan.</p>
 */
class SupplyPlanningProjectionCommunityContractTest {

    @Test
    void locationExecutionPolicyShouldDefaultToParentProfileAndAcceptResolvedTypedValues() {

        SupplyPlanExecutionProfile perfilExecucaoSupplyPlan = new SupplyPlanExecutionProfile();
        perfilExecucaoSupplyPlan.setGeraRequisicoesInbound(false);
        perfilExecucaoSupplyPlan.setGeraOrdensProducaoPlanejadas(true);
        perfilExecucaoSupplyPlan.setTrataPoliticaEstoqueComoDrp(false);

        SupplyPlanningProjection supplyPlanningProjection = new SupplyPlanningProjection(
                null,
                perfilExecucaoSupplyPlan,
                new FakeSupplyNetworkProjection(),
                null,
                null,
                new Location("LOC-POLICY"),
                null,
                null);

        Assertions.assertFalse(supplyPlanningProjection.isGenerateInbound());
        Assertions.assertTrue(supplyPlanningProjection.isGeneratePlannedProductionOrder());
        Assertions.assertFalse(supplyPlanningProjection.isTreatPolicyAsDrp());

        supplyPlanningProjection.configuraPoliticaExecucaoLocation(true, false, true);

        Assertions.assertTrue(supplyPlanningProjection.isGenerateInbound());
        Assertions.assertFalse(supplyPlanningProjection.isGeneratePlannedProductionOrder());
        Assertions.assertTrue(supplyPlanningProjection.isTreatPolicyAsDrp());

    }

    @Test
    void productionPlanOutputIndexShouldRejectMissingProductionVersionBeforeMapAccess() {

        SupplyPlanningProjection supplyPlanningProjection = getSupplyPlanningProjection();

        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> supplyPlanningProjection.getProductionPlanLinhaOutput(0, (ProductionVersion) null));

        Assertions.assertTrue(illegalArgumentException.getMessage().contains(
                "SupplyPlanningProjection indexes production plan lines only by real production versions"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains("received null"));

    }

    @Test
    void productionPlanInputIndexShouldRejectSentinelProductionVersionBeforeMapAccess() {

        SupplyPlanningProjection supplyPlanningProjection = getSupplyPlanningProjection();

        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> supplyPlanningProjection.getProductionPlanLinhaInput(
                        0,
                        criaVersaoProducaoSentinela()));

        Assertions.assertTrue(illegalArgumentException.getMessage().contains(
                "SupplyPlanningProjection indexes production plan lines only by real production versions"));
        Assertions.assertTrue(illegalArgumentException.getMessage().contains(
                "DEFAULT_PRODUCTION_VERSION"));

    }

    @Test
    void productionPlanWriteByRoutingAndBomShouldRejectMissingViableProductionVersion() {

        Material material = new Material("MAT-01");
        Location location = new Location("LOC-01");
        Routing roteiro = getRoteiro("ROUTING-01", location, material);
        BillOfMaterials listaTecnica = getListaTecnica("BOM-01", location, material);
        SupplyPlanningProjection supplyPlanningProjection = getSupplyPlanningProjectionWithCompleteMaterialScope();

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> supplyPlanningProjection.setQuantidadeProductionPlan(
                        0,
                        roteiro,
                        listaTecnica,
                        10.0d,
                        Constantes.FirmePlanejado.PLANEJADO,
                        Constantes.TipoPlano.PLANO_IRRESTRITO,
                        null));

        Assertions.assertTrue(illegalStateException.getMessage().contains(
                "SupplyPlanningProjection requires a viable production version before writing production plan"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("routing=ROUTING-01"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("bom=BOM-01"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("location=LOC-01"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("output material=MAT-01"));

    }

    @Test
    void directSupplyLineIndexingShouldRejectNullLinesBeforeMapAccess() {

        SupplyPlanningProjection supplyPlanningProjection = getSupplyPlanningProjection();

        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addDistributionPlanItemInbound(null),
                "SupplyPlanningProjection cannot index null Distribution Plan line during inbound Distribution Plan indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addDistributionPlanItemOutbound(null),
                "SupplyPlanningProjection cannot index null Distribution Plan line during outbound Distribution Plan indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addProductionPlanLinhaOutput(null),
                "SupplyPlanningProjection cannot index null Production Plan line during Production Plan output indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addProductionPlanLinhaInput(null),
                "SupplyPlanningProjection cannot index null Production Plan line during Production Plan input indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addInventoryPlanLinha(null),
                "SupplyPlanningProjection cannot index null Inventory Plan line during Inventory Plan indexing.");

    }

    @Test
    void directSupplyLineIndexingShouldRejectBrokenKeysBeforeCalendarAccess() {

        SupplyPlanningProjection supplyPlanningProjection = getSupplyPlanningProjection();

        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addDistributionPlanItemInbound(new DistributionPlanItem()),
                "SupplyPlanningProjection requires Distribution Plan line with supply plan, origin, destination, material, shipping date and receiving date before inbound Distribution Plan indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addDistributionPlanItemOutbound(new DistributionPlanItem()),
                "SupplyPlanningProjection requires Distribution Plan line with supply plan, origin, destination, material, shipping date and receiving date before outbound Distribution Plan indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addProductionPlanLinhaOutput(new ProductionPlanItem()),
                "SupplyPlanningProjection requires Production Plan line with supply plan, location, output material, production version, routing, bill of materials and reference date before Production Plan output indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addProductionPlanLinhaInput(new ProductionPlanItem()),
                "SupplyPlanningProjection requires Production Plan line with supply plan, location, output material, production version, routing, bill of materials and reference date before Production Plan input indexing.");
        assertIllegalArgumentMessage(
                () -> supplyPlanningProjection.addInventoryPlanLinha(new InventoryPlanItem()),
                "SupplyPlanningProjection requires Inventory Plan line with supply plan, location, material and reference date before Inventory Plan indexing.");

    }

    @Test
    void directSupplyLineIndexingShouldRejectMissingProjectionCalendarAfterLineValidation() {

        SupplyPlanningProjection supplyPlanningProjection = getSupplyPlanningProjection();
        SupplyPlan supplyPlan = new SupplyPlan();
        Material material = new Material("MAT-01");
        Location locationDestino = new Location("LOC-DEST");
        Location locationOrigem = new Location("LOC-ORIG");
        LocalDateTime dataReferencia = LocalDateTime.of(2026, 7, 3, 0, 0);
        Routing roteiro = getRoteiro("ROUTING-01", locationDestino, material);
        BillOfMaterials listaTecnica = getListaTecnica("BOM-01", locationDestino, material);

        assertIllegalStateMessage(
                () -> supplyPlanningProjection.addDistributionPlanItemInbound(new DistributionPlanItem(
                        new DistributionPlanItem.DistributionPlanItemKey(
                                supplyPlan,
                                locationDestino,
                                locationOrigem,
                                material,
                                dataReferencia,
                                dataReferencia))),
                "SupplyPlanningProjection requires calendar before inbound Distribution Plan indexing.");
        assertIllegalStateMessage(
                () -> supplyPlanningProjection.addProductionPlanLinhaOutput(new ProductionPlanItem(
                        new ProductionPlanItem.ProductionPlanLinhaCompositeKey(
                                supplyPlan,
                                locationDestino,
                                criaVersaoProducaoSentinela(),
                                roteiro,
                                listaTecnica,
                                dataReferencia),
                        material)),
                "SupplyPlanningProjection requires calendar before Production Plan output indexing.");
        assertIllegalStateMessage(
                () -> supplyPlanningProjection.addInventoryPlanLinha(new InventoryPlanItem(
                        new InventoryPlanItem.InventoryPlanLinhaCompositeKey(
                                supplyPlan,
                                locationDestino,
                                material,
                                dataReferencia))),
                "SupplyPlanningProjection requires calendar before Inventory Plan indexing.");

    }

    @Test
    void productionPlanIndexingShouldUseCanonicalProductionMasterData() {

        SupplyNetworkProjection supplyNetworkProjection = mock(SupplyNetworkProjection.class);
        CalendarioSimples calendario = mock(CalendarioSimples.class);
        Location location = new Location("LOC-CANONICAL");
        Material material = new Material("MAT-CANONICAL");
        Routing roteiroPersistido = getRoteiro("ROUTING-CANONICAL", location, material);
        BillOfMaterials listaTecnicaPersistida = getListaTecnica("BOM-CANONICAL", location, material);
        Routing roteiroProjetado = getRoteiro("ROUTING-CANONICAL", location, material);
        BillOfMaterials listaTecnicaProjetada = getListaTecnica("BOM-CANONICAL", location, material);
        ProductionVersion versaoPersistida = new ProductionVersion();
        versaoPersistida.setId("PV-CANONICAL");
        ProductionVersion versaoProjetada = new ProductionVersion(
                "PV-CANONICAL",
                location,
                1,
                roteiroProjetado,
                listaTecnicaProjetada);
        LocalDateTime dataReferencia = LocalDateTime.of(2026, 8, 1, 0, 0);
        SupplyPlan supplyPlan = new SupplyPlan();

        when(supplyNetworkProjection.getConversaoUnidadeMedidaProjection()).thenReturn(null);
        when(supplyNetworkProjection.getRoteiroFromId("ROUTING-CANONICAL"))
                .thenReturn(Optional.of(roteiroProjetado));
        when(supplyNetworkProjection.getListaTecnicaFromId("BOM-CANONICAL"))
                .thenReturn(Optional.of(listaTecnicaProjetada));
        when(supplyNetworkProjection.getVersaoProducaoFromId("PV-CANONICAL", true))
                .thenReturn(Optional.of(versaoProjetada));
        when(calendario.getPosicaoPeriodo(dataReferencia)).thenReturn(0);

        SupplyPlanningProjection supplyPlanningProjection = new SupplyPlanningProjection(
                supplyPlan,
                null,
                supplyNetworkProjection,
                null,
                calendario,
                location,
                null,
                null);
        ProductionPlanItem productionPlanLinha = new ProductionPlanItem(
                new ProductionPlanItem.ProductionPlanLinhaCompositeKey(
                        supplyPlan,
                        location,
                        versaoPersistida,
                        roteiroPersistido,
                        listaTecnicaPersistida,
                        dataReferencia),
                material);

        supplyPlanningProjection.addProductionPlanLinhaOutput(productionPlanLinha);

        Assertions.assertEquals(
                1,
                supplyPlanningProjection.getProductionPlanLinhaOutput(0, versaoProjetada).size());
        Assertions.assertSame(
                productionPlanLinha,
                supplyPlanningProjection.getProductionPlanLinhaOutput(0, versaoProjetada).element());

    }

    @Test
    void multiLocationProjectionShouldRejectMissingSupplyNetworkProjectionBeforeConstructorAccess() {

        assertIllegalArgumentMessage(
                () -> new SupplyPlanningMultiplasLocationsProjection(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null),
                "SupplyPlanningMultiplasLocationsProjection requires Supply Network projection.");

    }

    @Test
    void multiLocationProjectionShouldRejectNullLocalProjectionBeforeMapAccess() {

        SupplyPlanningMultiplasLocationsProjection supplyPlanningMultiplasLocationsProjection =
                getSupplyPlanningMultiplasLocationsProjection();

        assertIllegalArgumentMessage(
                () -> supplyPlanningMultiplasLocationsProjection.addSupplyPlanningProjection(null),
                "SupplyPlanningMultiplasLocationsProjection cannot index null Supply Planning projection.");

    }

    @Test
    void multiLocationProjectionShouldRejectLocalProjectionWithoutLocationBeforeIndexing() {

        SupplyPlanningMultiplasLocationsProjection supplyPlanningMultiplasLocationsProjection =
                getSupplyPlanningMultiplasLocationsProjection();

        assertIllegalArgumentMessage(
                () -> supplyPlanningMultiplasLocationsProjection.addSupplyPlanningProjection(
                        getSupplyPlanningProjection()),
                "SupplyPlanningMultiplasLocationsProjection requires local Supply Planning projection with location.");

    }

    @Test
    void multiLocationProjectionShouldRejectDuplicatedLocationBeforeOverwrite() {

        Location location = new Location("LOC-DUP");
        SupplyPlanningMultiplasLocationsProjection supplyPlanningMultiplasLocationsProjection =
                getSupplyPlanningMultiplasLocationsProjection();

        supplyPlanningMultiplasLocationsProjection.addSupplyPlanningProjection(
                getSupplyPlanningProjection(location));

        assertIllegalArgumentMessage(
                () -> supplyPlanningMultiplasLocationsProjection.addSupplyPlanningProjection(
                        getSupplyPlanningProjection(location)),
                "SupplyPlanningMultiplasLocationsProjection received duplicated Supply Planning projection for location LOC-DUP.");

    }

    private static SupplyPlanningProjection getSupplyPlanningProjection() {

        return new SupplyPlanningProjection(
                null,
                null,
                new FakeSupplyNetworkProjection(),
                null,
                null,
                null,
                null,
                null);

    }

    private static SupplyPlanningProjection getSupplyPlanningProjection(Location location) {

        return new SupplyPlanningProjection(
                null,
                null,
                new FakeSupplyNetworkProjection(),
                null,
                null,
                location,
                null,
                null);

    }

    private static SupplyPlanningMultiplasLocationsProjection getSupplyPlanningMultiplasLocationsProjection() {

        return new SupplyPlanningMultiplasLocationsProjection(
                null,
                null,
                new FakeSupplyNetworkProjection(),
                null,
                null,
                null);

    }

    private static SupplyPlanningProjection getSupplyPlanningProjectionWithCompleteMaterialScope() {

        return new SupplyPlanningProjection(
                null,
                null,
                new FakeSupplyNetworkProjection(),
                null,
                null,
                null,
                new MaterialProjectionCompleto(),
                null);

    }

    private static Routing getRoteiro(
            String id,
            Location location,
            Material material) {

        Routing roteiro = new Routing();
        roteiro.setId(id);
        roteiro.setLocation(location);
        roteiro.setMaterialOutput(material);
        return roteiro;

    }

    private static BillOfMaterials getListaTecnica(
            String id,
            Location location,
            Material material) {

        BillOfMaterials listaTecnica = new BillOfMaterials();
        listaTecnica.setId(id);
        listaTecnica.setLocation(location);
        listaTecnica.setMaterialOutput(material);
        return listaTecnica;

    }

    private static void assertIllegalArgumentMessage(
            Executable executable,
            String expectedMessage) {

        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                executable);

        Assertions.assertEquals(expectedMessage, illegalArgumentException.getMessage());

    }

    private static void assertIllegalStateMessage(
            Executable executable,
            String expectedMessage) {

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                executable);

        Assertions.assertEquals(expectedMessage, illegalStateException.getMessage());

    }

    private static class FakeSupplyNetworkProjection extends SupplyNetworkProjection {

        @Override
        public UnidadeMedidaProjection getConversaoUnidadeMedidaProjection() {

            return null;

        }

        @Override
        public Optional<ProductionVersion> getVersaoProducaoViavelPrioritaria(
                Routing roteiro,
                BillOfMaterials listaTecnica) {

            return Optional.empty();

        }

        @Override
        public Optional<ProductionVersion> getVersaoProducaoViavelPrioritaria(
                Location location,
                Material material,
                boolean consideraVersoesProducaoParalelas,
                Collection<Material> possiveisMateriaisInput) {

            return Optional.empty();

        }

    }

    private static ProductionVersion criaVersaoProducaoSentinela() {

        ProductionVersion versaoProducao = new ProductionVersion();
        versaoProducao.setId(ProductionVersion.ID_VERSAO_PRODUCAO_VAZIA);
        return versaoProducao;

    }

}
