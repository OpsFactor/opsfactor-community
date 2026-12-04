package com.opsfactor.community.capability.supplyplanning.supplyplan.projection;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnidadeMedida;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha.PropagacaoDemandaDireta.NAO_PROPAGADA;
import static com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha.PropagacaoDemandaDireta.PROPAGADA;
import static com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha.TipoDemandaDireta.CARTEIRA;
import static com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha.TipoDemandaDireta.PLANO_DEMANDA;
import static com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha.ValorDemandaDireta.GROSS;
import static java.util.concurrent.TimeUnit.SECONDS;

/**
 * Contratos diretos da projection de demanda direta considerada.
 *
 * <p>A factory protege snapshots vindos do repository. Estes testes cobrem a
 * outra borda: chamadas diretas feitas por rotinas de Supply Planning, testes
 * ou overlays Enterprise precisam falhar antes de inserir chaves quebradas no
 * BI em memoria por material/location/periodo.</p>
 */
class DemandaDiretaConsideradaProjectionTest {

    @Test
    void constructorShouldRejectMissingSupplyPlanOrCalendarBeforeIndexCreation() {

        IllegalArgumentException missingSupplyPlanException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> new DemandaDiretaConsideradaProjection(
                        null,
                        getCalendarioTeste(),
                        Mockito.mock(UnidadeMedidaProjection.class)));
        Assertions.assertEquals(
                "Direct demand considered projection requires supply plan and calendar.",
                missingSupplyPlanException.getMessage());

        IllegalArgumentException missingCalendarException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> new DemandaDiretaConsideradaProjection(
                        new SupplyPlan(),
                        null,
                        Mockito.mock(UnidadeMedidaProjection.class)));
        Assertions.assertEquals(
                "Direct demand considered projection requires supply plan and calendar.",
                missingCalendarException.getMessage());

    }

    @Test
    void addDemandLineShouldRejectBrokenFunctionalKeyBeforeBiMutation() {

        DemandaDiretaConsideradaProjection demandaDiretaConsideradaProjection =
                getDemandaDiretaConsideradaProjection();

        IllegalArgumentException nullLineException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> demandaDiretaConsideradaProjection.addDemandPlanRestritoEIrrestritoLinha(null));
        Assertions.assertEquals(
                "Direct demand considered projection cannot index null line.",
                nullLineException.getMessage());

        IllegalArgumentException missingCompositeKeyException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> demandaDiretaConsideradaProjection.addDemandPlanRestritoEIrrestritoLinha(
                        new DemandaDiretaConsideradaLinha()));
        Assertions.assertEquals(
                "Direct demand considered projection requires line with supply plan, location, material and reference date before indexing.",
                missingCompositeKeyException.getMessage());

        IllegalArgumentException missingLocationIdException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> demandaDiretaConsideradaProjection.addDemandPlanRestritoEIrrestritoLinha(
                        getDemandaDiretaConsideradaLinha(
                                new Location(" "),
                                new Produto("MAT-01"),
                                LocalDateTime.of(2026, 1, 1, 0, 0))));
        Assertions.assertEquals(
                "Direct demand considered projection requires line location with id before indexing.",
                missingLocationIdException.getMessage());

        IllegalArgumentException missingMaterialIdException = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> demandaDiretaConsideradaProjection.addDemandPlanRestritoEIrrestritoLinha(
                        getDemandaDiretaConsideradaLinha(
                                new Location("LOC-01"),
                                new Produto(" "),
                                LocalDateTime.of(2026, 1, 1, 0, 0))));
        Assertions.assertEquals(
                "Direct demand considered projection requires line material with id before indexing.",
                missingMaterialIdException.getMessage());

        Assertions.assertTrue(
                demandaDiretaConsideradaProjection.getAllDemandaDiretaConsideradaLinha().isEmpty());

    }

    @Test
    void addDemandLineShouldKeepFirstLineWhenSameMonthlyFunctionalKeyIsRepeated() {

        DemandaDiretaConsideradaProjection demandaDiretaConsideradaProjection =
                new DemandaDiretaConsideradaProjection(
                        new SupplyPlan(),
                        getCalendarioMensalTeste(),
                        Mockito.mock(UnidadeMedidaProjection.class));
        Location location = new Location("LOC-01");
        Produto material = new Produto("MAT-01");
        DemandaDiretaConsideradaLinha demandaDiretaConsideradaLinhaPrimeira =
                getDemandaDiretaConsideradaLinha(
                        location,
                        material,
                        LocalDateTime.of(2026, 1, 1, 0, 0));
        DemandaDiretaConsideradaLinha demandaDiretaConsideradaLinhaDuplicada =
                getDemandaDiretaConsideradaLinha(
                        location,
                        material,
                        LocalDateTime.of(2026, 1, 20, 0, 0));

        demandaDiretaConsideradaProjection.addDemandPlanRestritoEIrrestritoLinha(
                demandaDiretaConsideradaLinhaPrimeira);
        demandaDiretaConsideradaProjection.addDemandPlanRestritoEIrrestritoLinha(
                demandaDiretaConsideradaLinhaDuplicada);

        /*
         * A deduplicacao mensal e uma regra transicional intencional: se o
         * banco ainda tiver horarios diferentes no mesmo mes, a projection
         * mantem a primeira linha lida para nao dobrar a demanda no Supply Plan.
         */
        Assertions.assertEquals(
                1,
                demandaDiretaConsideradaProjection.getAllDemandaDiretaConsideradaLinha().size());
        Assertions.assertSame(
                demandaDiretaConsideradaLinhaPrimeira,
                demandaDiretaConsideradaProjection.getDemandaDiretaConsideradaLinha(
                                location,
                                material,
                                0)
                        .get());

    }

    @Test
    void concurrentSourcesAccumulateOnTheSameIndexedBucket() throws Exception {
        int fontes = 4;
        int parcelasPorFonte = 200;
        Location origem = new Location("LOC-01");
        Produto material = new Produto("MAT-01");
        UnidadeMedida unidade = new UnidadeMedida("EA");
        UnidadeMedidaProjection conversao = Mockito.mock(UnidadeMedidaProjection.class);
        Mockito.when(conversao.getConversaoParaUnidadeDestino(material, unidade, unidade)).thenReturn(1.0);
        var projection = Mockito.spy(new DemandaDiretaConsideradaProjection(
                new SupplyPlan(), getCalendarioMensalTeste(), conversao));
        var primeirasConsultas = new CyclicBarrier(fontes);
        var quantidadeConsultas = new AtomicInteger();
        Mockito.doAnswer(invocacao -> {
            Object resultado = invocacao.callRealMethod();
            if (quantidadeConsultas.incrementAndGet() <= fontes) {
                primeirasConsultas.await(10, SECONDS);
            }
            return resultado;
        }).when(projection).getDemandaDiretaConsideradaLinha(origem, material, 0);

        List<Future<DemandaDiretaConsideradaLinha>> tarefas = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(fontes)) {
            for (int fonte = 0; fonte < fontes; fonte++) {
                boolean remessaEmSeparacao = fonte % 2 == 0;
                tarefas.add(executor.submit(() -> {
                    var linha = projection.getOrAddDemandaDiretaConsideradaLinha(origem, material, 0);
                    linha.setUnidadeMedida(unidade);
                    for (int parcela = 0; parcela < parcelasPorFonte; parcela++) {
                        linha.addQuantidadeOriginal(2.0, unidade, PLANO_DEMANDA, PROPAGADA, conversao);
                        linha.adicionaParcelaDaOrdem(3.0, remessaEmSeparacao);
                        linha.addQuantidadeOriginal(3.0, unidade, CARTEIRA, NAO_PROPAGADA, conversao);
                        linha.addValorOriginal(7.0, CARTEIRA, NAO_PROPAGADA, GROSS);
                    }
                    return linha;
                }));
            }
            var linha = tarefas.getFirst().get(20, SECONDS);
            for (var tarefa : tarefas) {
                Assertions.assertSame(linha, tarefa.get(20, SECONDS));
            }
            int parcelas = fontes * parcelasPorFonte;
            Assertions.assertEquals(List.of(linha), projection.getAllDemandaDiretaConsideradaLinha());
            Assertions.assertEquals(parcelas * 2.0, linha.getQuantidadePlanoDemandaOriginalPropagadaLocationInterna());
            Assertions.assertEquals(parcelas * 3.0, linha.getQuantidadeCarteiraOriginal());
            Assertions.assertEquals(parcelas * 7.0, linha.getGrossSalesCarteiraOriginal());
            Assertions.assertEquals(parcelas * 1.5, linha.getQuantidadeSaldoSemRemessa());
            Assertions.assertEquals(parcelas * 1.5, linha.getQuantidadeRemessaEmSeparacao());
        }
    }

    private static DemandaDiretaConsideradaProjection getDemandaDiretaConsideradaProjection() {

        return new DemandaDiretaConsideradaProjection(
                new SupplyPlan(),
                getCalendarioTeste(),
                Mockito.mock(UnidadeMedidaProjection.class));

    }

    private static DemandaDiretaConsideradaLinha getDemandaDiretaConsideradaLinha(
            Location location,
            Produto material,
            LocalDateTime dataReferencia) {

        return new DemandaDiretaConsideradaLinha(
                new DemandaDiretaConsideradaLinha.DemandaDiretaConsideradaLinhaCompositeKey(
                        new SupplyPlan(),
                        location,
                        material,
                        dataReferencia));

    }

    private static CalendarioSimples getCalendarioTeste() {

        return CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.DIARIO,
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 1, 3, 0, 0));

    }

    private static CalendarioSimples getCalendarioMensalTeste() {

        return CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.MENSAL,
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 3, 1, 0, 0));

    }

}
