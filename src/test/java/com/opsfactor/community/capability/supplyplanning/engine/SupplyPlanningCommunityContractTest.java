package com.opsfactor.community.capability.supplyplanning.engine;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.MaterialProjectionCompleto;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjection;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.ConsideredDirectDemandItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.DemandaDiretaConsideradaProjection;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;

/**
 * Contratos Community das rotinas heuristicas de Supply Planning.
 *
 * <p>Estes testes cobrem bordas fail-fast que devem ocorrer antes de mutar a
 * projection em memoria. Assim mantemos claro quando o Community precisa de
 * master data operacional minima, sem cair em NPE ou mensagens genericas.</p>
 */
class SupplyPlanningCommunityContractTest {

    @Test
    void positiveProductionAdjustmentShouldRejectMissingSimpleProductionVersionBeforeWritingPlan() {

        Material material = new Material("MAT-01");
        Location location = new Location("LOC-01");
        SupplyPlanningProjection supplyPlanningProjection = new SupplyPlanningProjection(
                null,
                null,
                new FakeSupplyNetworkProjection(),
                null,
                null,
                location,
                new MaterialProjectionCompleto(),
                null);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> SupplyPlanning.modificaProducaoTotalMaterial(
                        10.0d,
                        supplyPlanningProjection,
                        0,
                        material,
                        Constantes.TipoPlano.PLANO_IRRESTRITO,
                        Constantes.FirmePlanejado.PLANEJADO,
                        null));

        Assertions.assertTrue(illegalStateException.getMessage().contains(
                "SupplyPlanning positive production adjustment requires a viable simple production version"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("material=MAT-01"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("location=LOC-01"));

    }

    @Test
    void safetyStockUpdateShouldRejectMissingCalculationModelBeforeUpdatingProjectedSafetyStock() {

        Material material = new Material("MAT-02");
        Location location = new Location("LOC-02");
        CalendarioSimples calendario = CalendarioSimples.criaCalendarioDeDatas(
                Constantes.TamanhoBucket.MENSAL,
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 1, 1, 0, 0));
        SupplyPlanningProjection supplyPlanningProjection = new SupplyPlanningProjection(
                null,
                new SupplyPlanExecutionProfile(),
                new FakeSupplyNetworkProjection(),
                new FakePoliticaEstoquesProjection(),
                calendario,
                location,
                null,
                null);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> SupplyPlanning.atualizaEstoqueSeguranca(
                        supplyPlanningProjection,
                        material,
                        Constantes.TipoPlano.PLANO_IRRESTRITO));

        Assertions.assertTrue(illegalStateException.getMessage().contains(
                "SupplyPlanning heuristic safety stock calculation requires QUANTITY or DAYS"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("calculation model=null"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("material=MAT-02"));
        Assertions.assertTrue(illegalStateException.getMessage().contains("location=LOC-02"));

    }

    /** A carteira permanece na janela real, enquanto só a previsão média completa a cobertura. */
    @Test
    void safetyStockShouldCompleteMissingDaysAndClearLastTargetWhenDisabled() {

        var perfil = new SupplyPlanExecutionProfile();
        Assertions.assertFalse(perfil.getUseDemandPlanAverageBeyondHorizon());
        var material = new Material("MAT");
        var local = new Location("LOC");
        var unidade = new UnitOfMeasure("UN");
        var plano = Constantes.TipoPlano.PLANO_IRRESTRITO;
        var hoje = LocalDateTime.of(2026, 1, 1, 0, 0);
        var calendario = CalendarioSimples.criaCalendarioDeDatas(
                Constantes.TamanhoBucket.DIARIO, hoje, hoje, hoje.plusDays(2));
        var projection = mock(SupplyPlanningProjection.class);
        var demanda = mock(DemandaDiretaConsideradaProjection.class);
        var parametros = mock(CadastroEParametrosProjection.class);
        var politica = mock(PoliticaEstoquesProjection.class);
        when(projection.getCalendario()).thenReturn(calendario);
        when(projection.getLocation()).thenReturn(local);
        when(projection.getPerfilExecucaoSupplyPlanConsiderado()).thenReturn(perfil);
        when(projection.getDemandaDiretaConsideradaProjection()).thenReturn(demanda);
        when(projection.getPoliticaEstoquesProjection()).thenReturn(politica);
        when(projection.getCadastroEParametrosProjection()).thenReturn(parametros);
        when(parametros.getParametrosGlobais()).thenReturn(mock(GlobalParameters.class));
        when(parametros.getSNPUnidadeMedidaPadrao(material, local)).thenReturn(unidade);
        when(politica.getSNPModeloCalculoSafetyStock(anyInt(), eq(material), eq(local)))
                .thenReturn(Constantes.SNPCalculoSafetyStock.DAYS);
        when(politica.getSNPEstoqueSegurancaDrpOuTargetKanban(anyInt(), eq(material), eq(local))).thenReturn(2.0);
        when(politica.getSNPEstoqueMaximoDrp(anyInt(), eq(material), eq(local))).thenReturn(3.0);

        // Média de (24 + 6) / 3 = 10. O último dia tem consumo total 40, incluindo carteira.
        var forecast = ConsideredDirectDemandItem.TipoDemandaDireta.PLANO_DEMANDA;
        when(demanda.getQuantidadeOriginal(local, material, 2, forecast,
                ConsideredDirectDemandItem.PropagacaoDemandaDireta.NAO_PROPAGADA, unidade)).thenReturn(24.0);
        when(demanda.getQuantidadeOriginal(local, material, 2, forecast,
                ConsideredDirectDemandItem.PropagacaoDemandaDireta.PROPAGADA, unidade)).thenReturn(6.0);
        when(demanda.getQuantidadeOriginal(local, material, 2, ConsideredDirectDemandItem.TipoDemandaDireta.TOTAL,
                ConsideredDirectDemandItem.PropagacaoDemandaDireta.TOTAL, unidade)).thenReturn(40.0);
        perfil.setUseDemandPlanAverageBeyondHorizon(true);
        SupplyPlanning.atualizaEstoqueSeguranca(projection, material, plano);
        verify(projection).setQuantidadeEstoqueSeguranca(0, material, 40, unidade, plano);
        verify(projection).setQuantidadeEstoqueSeguranca(1, material, 50, unidade, plano);
        verify(projection).setQuantidadeEstoqueSeguranca(2, material, 20, unidade, plano);
        verify(projection).setQuantidadeEstoqueMaximo(2, material, 30, unidade, plano);

        clearInvocations(projection);
        perfil.setUseDemandPlanAverageBeyondHorizon(false);
        SupplyPlanning.atualizaEstoqueSeguranca(projection, material, plano);
        verify(projection).setQuantidadeEstoqueSeguranca(1, material, 40, unidade, plano);
        verify(projection).setQuantidadeEstoqueSeguranca(2, material, 0, unidade, plano);
        verify(projection).setQuantidadeEstoqueMaximo(2, material, 0, unidade, plano);

    }

    @Test
    void safetyStockCoverageShouldUseZeroForNegativeForecastAndPreserveOutboundTransfers() {

        Material material = new Material("MAT-SS");
        Location location = new Location("LOC-SS");
        UnitOfMeasure unidade = new UnitOfMeasure("UN");
        int periodo = 1;
        Constantes.TipoPlano plano = Constantes.TipoPlano.PLANO_IRRESTRITO;
        SupplyPlanningProjection supplyPlanningProjection = mock(SupplyPlanningProjection.class);
        DemandaDiretaConsideradaProjection demandaDireta = mock(DemandaDiretaConsideradaProjection.class);
        when(supplyPlanningProjection.getLocation()).thenReturn(location);
        when(supplyPlanningProjection.getDemandaDiretaConsideradaProjection()).thenReturn(demandaDireta);
        when(demandaDireta.getQuantidadeOriginal(
                location,
                material,
                periodo,
                ConsideredDirectDemandItem.TipoDemandaDireta.TOTAL,
                ConsideredDirectDemandItem.PropagacaoDemandaDireta.TOTAL,
                unidade)).thenReturn(-3.0d, Double.NEGATIVE_INFINITY);
        when(supplyPlanningProjection.getQuantidadeDistributionPlanOutboundParaClientes(
                Constantes.ReferenciaPeriodo.CONSUMO_CAPACIDADE,
                periodo,
                material,
                Constantes.FirmePlanejado.PLANEJADO,
                plano,
                unidade)).thenReturn(4.0d);

        Assertions.assertEquals(
                4.0d,
                SupplyPlanning.getDemandaDiretaConsideradaParaEstoqueSeguranca(
                        supplyPlanningProjection, periodo, material, plano, unidade));
        IllegalStateException exception = Assertions.assertThrows(
                IllegalStateException.class,
                () -> SupplyPlanning.getDemandaDiretaConsideradaParaEstoqueSeguranca(
                        supplyPlanningProjection, periodo, material, plano, unidade));
        Assertions.assertTrue(exception.getMessage().contains("material MAT-SS / location LOC-SS / period 1"));

    }

    @Test
    void lotSegmentationShouldRejectProcessTimeGreaterThanShelfLifeAsInvalidMasterData() {

        Material material = new Material("MAT-03");
        Location location = new Location("LOC-03");
        CalendarioSimples calendario = CalendarioSimples.criaCalendarioDeDatas(
                Constantes.TamanhoBucket.MENSAL,
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 1, 1, 0, 0));

        /*
         * Aging por lote e shelf-life sao capabilities Enterprise, mas a
         * rotina matematica fica no Community porque tambem e util ao overlay.
         * Quando o cadastro privado informa tempo de processo maior que o
         * prazo de validade, a falha e dado mestre invalido, nao capability
         * ausente.
         */
        IllegalArgumentException illegalArgumentException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> SupplyPlanning.getNumeroSegmentosLotes(
                        location,
                        material,
                        calendario,
                        new FakeCadastroEParametrosProjectionComLotesInvalidos()));

        Assertions.assertEquals(
                "Process Time cannot be larger than Shelf Life for Material MAT-03 / Location LOC-03",
                illegalArgumentException.getMessage());

    }

    @Test
    void supplyPlanningSourceShouldNotKeepLegacyHeuristicImplementationBlocksCommented() throws IOException {

        Path communityWorkspaceDirectory = resolveCommunityWorkspaceDirectory();
        Path supplyPlanningSourcePath = communityWorkspaceDirectory.resolve(
                "src/main/java/com/opsfactor/community/capability/supplyplanning/engine/SupplyPlanning.java");
        String supplyPlanningSource = Files.readString(
                supplyPlanningSourcePath,
                StandardCharsets.UTF_8);

        /*
         * `SupplyPlanning` e o miolo heuristico Community. Comentarios de regra
         * sao importantes aqui, mas blocos antigos de implementacao escondem se
         * a heuristica atual usa snapshot de estoque, horizonte dinamico ou
         * calculo alternativo de safety stock.
         */
        Assertions.assertFalse(
                supplyPlanningSource.contains("//        float valorTotalOriginal")
                        || supplyPlanningSource.contains("//        int ultimoPeriodoConsiderado")
                        || supplyPlanningSource.contains("//            float frequenciaRessuprimento")
                        || supplyPlanningSource.contains("//        float estoqueAtual")
                        || supplyPlanningSource.contains("//                modificaProducaoPlanejadaTotalMaterial"),
                "SupplyPlanning nao deve manter blocos legados de implementacao comentados.");

    }

    private Path resolveCommunityWorkspaceDirectory() {

        Path currentDirectory = Paths.get("").toAbsolutePath().normalize();

        if ("community".equals(currentDirectory.getFileName().toString())
                || currentDirectory.getFileName().toString().startsWith("community-")) {
            return currentDirectory.getParent();
        }

        return currentDirectory;

    }

    private static class FakeSupplyNetworkProjection extends SupplyNetworkProjection {

        @Override
        public UnidadeMedidaProjection getConversaoUnidadeMedidaProjection() {

            return null;

        }

        @Override
        public CadastroEParametrosProjection getCadastroEParametrosProjection() {

            return new FakeCadastroEParametrosProjection();

        }

        @Override
        public Optional<ProductionVersion> getVersaoProducaoViavelPrioritaria(
                Location location,
                Material material,
                Collection<Material> possiveisMateriaisInput) {

            return Optional.empty();

        }

    }

    private static class FakeCadastroEParametrosProjection extends CadastroEParametrosProjection {

        @Override
        public UnitOfMeasure getSNPUnidadeMedidaPadrao(
                Material material,
                Location location) {

            return null;

        }

    }

    private static class FakeCadastroEParametrosProjectionComLotesInvalidos extends CadastroEParametrosProjection {

        @Override
        public Optional<Integer> getPrazoValidadeEmPeriodos(
                Location location,
                Material material,
                Calendario calendario) {

            return Optional.of(2);

        }

        @Override
        public Optional<Integer> getTempoProcessoEmPeriodos(
                Location location,
                Material material,
                Calendario calendario) {

            return Optional.of(3);

        }

    }

    private static class FakePoliticaEstoquesProjection extends PoliticaEstoquesProjection {

        @Override
        public Constantes.SNPModeloReabastecimento getSNPModeloReabastecimento(
                int posicaoPeriodo,
                Material material,
                Location location) {

            return Constantes.SNPModeloReabastecimento.DRP;

        }

        @Override
        public double getSNPEstoqueSegurancaDrpOuTargetKanban(
                int posicaoPeriodo,
                Material material,
                Location location) {

            return 1.0d;

        }

        @Override
        public double getSNPEstoqueMaximoDrp(
                int posicaoPeriodo,
                Material material,
                Location location) {

            return 1.0d;

        }

        @Override
        public Constantes.SNPCalculoSafetyStock getSNPModeloCalculoSafetyStock(
                int posicaoPeriodo,
                Material material,
                Location location) {

            return null;

        }

    }

}
