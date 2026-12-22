package com.opsfactor.community.capability.planningbook.keyfigure.projection;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.EditMode;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureInterface;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureStandard;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureStandardEnum;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureStandardSupplyPlanning;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.SupplyReferenceKeyFigure;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.dfudata.DFUDataKeyFigurePadrao;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes.TamanhoBucket;
import com.opsfactor.community.platform.utility.Constantes.TipoPlano;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class SupplyReferenceSeriesTest {

    @Test
    void sharedOpeningLeavesEmptyFlowsAvailableWithoutPublishingMovements() {
        var start = LocalDateTime.of(2026, 1, 1, 0, 0);
        var opening = start.minusSeconds(1);
        var earlierClose = start.minusMonths(1).minusSeconds(1);
        var januaryClose = start.plusMonths(1).minusSeconds(1);
        var februaryClose = start.plusMonths(2).minusSeconds(1);
        var mainCalendar = CalendarioSimples.criaCalendarioDeDatas(
                TamanhoBucket.MENSAL, start.minusMonths(2), start, februaryClose);
        var referenceCalendar = CalendarioSimples.criaCalendarioDeDatas(
                TamanhoBucket.MENSAL, opening, start, januaryClose);
        var demand = new KeyFigureStandardSupplyPlanning(KeyFigureStandardEnum.DEMANDA_TOTAL, TipoPlano.PLANO_TRABALHO);
        List<KeyFigureInterface> sourceFigures = List.of(demand,
                new KeyFigureStandardSupplyPlanning(KeyFigureStandardEnum.INBOUND_PLANEJADO, TipoPlano.PLANO_TRABALHO),
                new KeyFigureStandardSupplyPlanning(KeyFigureStandardEnum.PRODUCAO_PLANEJADA, TipoPlano.PLANO_TRABALHO),
                new KeyFigureStandard(KeyFigureStandardEnum.OUTBOUND_REMESSAS_PROJETADAS),
                new KeyFigureStandard(KeyFigureStandardEnum.OUTBOUND_FIRME),
                new KeyFigureStandard(KeyFigureStandardEnum.INBOUND_ESTOQUE_EM_TRANSITO),
                new KeyFigureStandard(KeyFigureStandardEnum.INBOUND_REMESSAS_EM_SEPARACAO),
                new KeyFigureStandard(KeyFigureStandardEnum.LIBERACAO_ESTOQUE_BLOQUEADO),
                new KeyFigureStandard(KeyFigureStandardEnum.SAIDA_ESTOQUE_EMPENHADO));
        var location = new Location("LOC");
        var material = new Material("SKU");
        var reference = mock(KeyFigureProjection.class);
        when(reference.getCalendario()).thenReturn(referenceCalendar);
        when(reference.getKeyFiguresApresentadosEOrdenados()).thenReturn(sourceFigures);
        when(reference.getDadosKeyFigure(demand)).thenReturn(List.of(DFUDataKeyFigurePadrao.builder()
                .location(location).produto(material).data(januaryClose).keyFigure(demand).valor(120.0).build()));

        var main = mock(KeyFigureProjection.class);
        var figures = new ArrayList<KeyFigureInterface>();
        when(main.getCalendario()).thenReturn(mainCalendar);
        when(main.getKeyFiguresApresentadosEOrdenados()).thenReturn(figures);

        SupplyReferenceSeries.append(main, reference);

        assertEquals(sourceFigures.size(), figures.size());
        for (var figure : figures) {
            var unavailable = ((SupplyReferenceKeyFigure) figure).unavailablePeriods();
            assertFalse(unavailable.containsKey(opening), figure.getId());
            assertFalse(unavailable.containsKey(januaryClose), figure.getId());
            assertTrue(unavailable.containsKey(earlierClose), figure.getId());
            assertTrue(unavailable.containsKey(februaryClose), figure.getId());
        }
        verify(main).getCalendario();
        verify(main, times(sourceFigures.size())).getKeyFiguresApresentadosEOrdenados();
        verify(main).addDadoDFUKeyFigurePadrao(location, material, januaryClose, figures.getFirst(), 120.0);
        verifyNoMoreInteractions(main);
    }

    @Test
    void displaysTheLaterReferenceOpeningInTheMatchingMonth() {
        var mayStart = LocalDateTime.of(2026, 5, 1, 0, 0);
        var julyStart = mayStart.plusMonths(2);
        var mayClose = mayStart.plusMonths(1).minusSeconds(1);
        var juneClose = julyStart.minusSeconds(1);
        var julyClose = julyStart.plusMonths(1).minusSeconds(1);
        var firstCalendar = CalendarioSimples.criaCalendarioDeDatas(
                TamanhoBucket.MENSAL, mayStart.minusSeconds(1), mayStart, julyClose);
        var secondCalendar = CalendarioSimples.criaCalendarioDeDatas(
                TamanhoBucket.MENSAL, juneClose, julyStart, julyClose);
        var demand = new KeyFigureStandardSupplyPlanning(KeyFigureStandardEnum.DEMANDA_TOTAL, TipoPlano.PLANO_TRABALHO);
        var stock = new KeyFigureStandardSupplyPlanning(KeyFigureStandardEnum.ESTOQUE, TipoPlano.PLANO_TRABALHO);
        var location = new Location("LOC");
        var material = new Material("SKU");
        var reference = mock(KeyFigureProjection.class);
        when(reference.getCalendario()).thenReturn(secondCalendar);
        when(reference.getKeyFiguresApresentadosEOrdenados()).thenReturn(List.of(demand, stock));
        when(reference.getDadosKeyFigure(demand)).thenReturn(List.of(DFUDataKeyFigurePadrao.builder()
                .location(location).produto(material).data(julyClose).keyFigure(demand).valor(120.0).build()));
        when(reference.getDadosKeyFigure(stock)).thenReturn(List.of(DFUDataKeyFigurePadrao.builder()
                .location(location).produto(material).data(juneClose).keyFigure(stock).valor(75.0).build()));

        var main = mock(KeyFigureProjection.class);
        var figures = new ArrayList<KeyFigureInterface>();
        when(main.getCalendario()).thenReturn(firstCalendar);
        when(main.getKeyFiguresApresentadosEOrdenados()).thenReturn(figures);

        SupplyReferenceSeries.append(main, reference);

        var referenceDemand = (SupplyReferenceKeyFigure) figures.getFirst();
        var referenceStock = (SupplyReferenceKeyFigure) figures.getLast();
        assertTrue(referenceDemand.unavailablePeriods().containsKey(mayClose));
        assertTrue(referenceStock.unavailablePeriods().containsKey(mayClose));
        assertFalse(referenceDemand.unavailablePeriods().containsKey(juneClose));
        assertFalse(referenceStock.unavailablePeriods().containsKey(juneClose));
        assertFalse(referenceDemand.unavailablePeriods().containsKey(julyClose));
        verify(main).getCalendario();
        verify(main, times(2)).getKeyFiguresApresentadosEOrdenados();
        verify(main).addDadoDFUKeyFigurePadrao(location, material, juneClose, referenceStock, 75.0);
        verify(main).addDadoDFUKeyFigurePadrao(location, material, julyClose, referenceDemand, 120.0);
        verifyNoMoreInteractions(main);
    }

    @Test
    void keepsReferenceFlowsAlreadyPlannedInTheMainOpeningMonth() {
        var mayStart = LocalDateTime.of(2026, 5, 1, 0, 0);
        var julyStart = mayStart.plusMonths(2);
        var juneClose = julyStart.minusSeconds(1);
        var julyClose = julyStart.plusMonths(1).minusSeconds(1);
        var referenceCalendar = CalendarioSimples.criaCalendarioDeDatas(
                TamanhoBucket.MENSAL, mayStart.minusSeconds(1), mayStart, julyClose);
        var mainCalendar = CalendarioSimples.criaCalendarioDeDatas(
                TamanhoBucket.MENSAL, juneClose, julyStart, julyClose);
        var demand = new KeyFigureStandardSupplyPlanning(KeyFigureStandardEnum.DEMANDA_TOTAL, TipoPlano.PLANO_TRABALHO);
        var location = new Location("LOC");
        var material = new Material("SKU");
        var reference = mock(KeyFigureProjection.class);
        when(reference.getCalendario()).thenReturn(referenceCalendar);
        when(reference.getKeyFiguresApresentadosEOrdenados()).thenReturn(List.of(demand));
        when(reference.getDadosKeyFigure(demand)).thenReturn(List.of(DFUDataKeyFigurePadrao.builder()
                .location(location).produto(material).data(juneClose).keyFigure(demand).valor(120.0).build()));

        var main = mock(KeyFigureProjection.class);
        var figures = new ArrayList<KeyFigureInterface>();
        when(main.getCalendario()).thenReturn(mainCalendar);
        when(main.getKeyFiguresApresentadosEOrdenados()).thenReturn(figures);

        SupplyReferenceSeries.append(main, reference);

        var referenceDemand = (SupplyReferenceKeyFigure) figures.getFirst();
        assertFalse(referenceDemand.unavailablePeriods().containsKey(juneClose));
        verify(main).addDadoDFUKeyFigurePadrao(location, material, juneClose, referenceDemand, 120.0);
    }

    @Test
    void distributesMonthlyReferenceFlowButKeepsStockAtTheMatchingClose() {

        LocalDateTime aprilStart = LocalDateTime.of(2026, 4, 1, 0, 0);
        LocalDateTime aprilEnd = LocalDateTime.of(2026, 4, 30, 23, 59, 59);
        LocalDateTime mayEnd = LocalDateTime.of(2026, 5, 1, 23, 59, 59);
        Calendario dailyCalendar = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                TamanhoBucket.DIARIO, aprilStart.minusDays(1), mayEnd);
        Calendario monthlyCalendar = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                TamanhoBucket.MENSAL, aprilStart, aprilEnd);
        Location location = new Location("LOC-1");
        Material material = new Material("MAT-1");
        KeyFigureStandardSupplyPlanning demand = new KeyFigureStandardSupplyPlanning(
                KeyFigureStandardEnum.DEMANDA_TOTAL, TipoPlano.PLANO_TRABALHO);
        KeyFigureStandardSupplyPlanning stock = new KeyFigureStandardSupplyPlanning(
                KeyFigureStandardEnum.ESTOQUE, TipoPlano.PLANO_TRABALHO);
        KeyFigureProjection reference = mock(KeyFigureProjection.class);
        when(reference.getCalendario()).thenReturn(monthlyCalendar);
        when(reference.getKeyFiguresApresentadosEOrdenados()).thenReturn(List.of(demand, stock));
        when(reference.getDadosKeyFigure(demand)).thenReturn(List.of(
                DFUDataKeyFigurePadrao.builder()
                        .location(location).produto(material).data(aprilEnd)
                        .keyFigure(demand).valor(300d).build()));
        when(reference.getDadosKeyFigure(stock)).thenReturn(List.of(
                DFUDataKeyFigurePadrao.builder()
                        .location(location).produto(material).data(aprilEnd)
                        .keyFigure(stock).valor(175d).build()));
        KeyFigureProjection main = mock(KeyFigureProjection.class);
        List<KeyFigureInterface> figures = new ArrayList<>(List.of(demand, stock));
        when(main.getCalendario()).thenReturn(dailyCalendar);
        when(main.getKeyFiguresApresentadosEOrdenados()).thenReturn(figures);

        SupplyReferenceSeries.append(main, reference);

        assertEquals(4, figures.size());
        assertEquals(demand, figures.get(0));
        assertEquals(stock, figures.get(1));
        SupplyReferenceKeyFigure referenceDemand = (SupplyReferenceKeyFigure) figures.get(2);
        SupplyReferenceKeyFigure referenceStock = (SupplyReferenceKeyFigure) figures.get(3);
        assertEquals(demand.getId() + " (Reference Plan)", referenceDemand.getId());
        assertEquals(EditMode.NOEDIT, referenceDemand.getEditModePadrao());
        assertFalse(referenceStock.getPadraoPermiteEdicao());
        assertEquals(2, referenceDemand.unavailablePeriods().size());
        assertTrue(referenceDemand.unavailablePeriods().containsKey(aprilStart.minusSeconds(1)));
        assertTrue(referenceDemand.unavailablePeriods().containsKey(mayEnd));
        assertEquals(31, referenceStock.unavailablePeriods().size());
        assertFalse(referenceStock.unavailablePeriods().containsKey(aprilEnd));
        verify(main).getCalendario();
        verify(main, times(2)).getKeyFiguresApresentadosEOrdenados();
        for (int day = 1; day <= 30; day++) {
            verify(main).addDadoDFUKeyFigurePadrao(
                    location, material, LocalDateTime.of(2026, 4, day, 23, 59, 59), referenceDemand, 10d);
        }
        verify(main).addDadoDFUKeyFigurePadrao(location, material, aprilEnd, referenceStock, 175d);
        verifyNoMoreInteractions(main);

    }

    @Test
    void onlyAggregatesWholeReferencePeriodsForShipmentFlow() {

        LocalDateTime inicio = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime fimDia = inicio.plusDays(1).minusSeconds(1);
        LocalDateTime fimSemana = inicio.plusWeeks(1).minusSeconds(1);
        Calendario diario = CalendarioSimples.criaCalendarioDeDatas(TamanhoBucket.DIARIO, inicio.minusDays(1), inicio, fimSemana);
        Calendario semanal = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(TamanhoBucket.SEMANAL, inicio, fimSemana);
        KeyFigureStandard saida = new KeyFigureStandard(KeyFigureStandardEnum.OUTBOUND_REMESSAS_PROJETADAS);
        Location location = new Location("LOC");
        Material material = new Material("SKU");
        KeyFigureProjection fonteSemanal = mock(KeyFigureProjection.class);
        when(fonteSemanal.getCalendario()).thenReturn(semanal);
        when(fonteSemanal.getKeyFiguresApresentadosEOrdenados()).thenReturn(List.of(saida));
        when(fonteSemanal.getDadosKeyFigure(saida)).thenReturn(List.of(
                DFUDataKeyFigurePadrao.builder().location(location).produto(material)
                        .data(fimSemana).keyFigure(saida).valor(70d).build()));
        KeyFigureProjection gradeDiaria = mock(KeyFigureProjection.class);
        List<KeyFigureInterface> figurasDiarias = new ArrayList<>();
        when(gradeDiaria.getCalendario()).thenReturn(diario);
        when(gradeDiaria.getKeyFiguresApresentadosEOrdenados()).thenReturn(figurasDiarias);

        SupplyReferenceSeries.append(gradeDiaria, fonteSemanal);

        var remessaReferencia = (SupplyReferenceKeyFigure) figurasDiarias.getFirst();
        assertTrue(remessaReferencia.unavailablePeriods().containsKey(fimDia));
        assertFalse(remessaReferencia.unavailablePeriods().containsKey(inicio.minusSeconds(1)));
        verify(gradeDiaria).getCalendario();
        verify(gradeDiaria).getKeyFiguresApresentadosEOrdenados();
        verifyNoMoreInteractions(gradeDiaria);

        KeyFigureProjection fonteDiaria = mock(KeyFigureProjection.class);
        when(fonteDiaria.getCalendario()).thenReturn(diario);
        when(fonteDiaria.getKeyFiguresApresentadosEOrdenados()).thenReturn(List.of(saida));
        when(fonteDiaria.getDadosKeyFigure(saida)).thenReturn(List.of(
                DFUDataKeyFigurePadrao.builder().location(location).produto(material)
                        .data(fimDia).keyFigure(saida).valor(70d).build()));
        KeyFigureProjection gradeSemanal = mock(KeyFigureProjection.class);
        List<KeyFigureInterface> figurasSemanais = new ArrayList<>();
        when(gradeSemanal.getCalendario()).thenReturn(semanal);
        when(gradeSemanal.getKeyFiguresApresentadosEOrdenados()).thenReturn(figurasSemanais);

        SupplyReferenceSeries.append(gradeSemanal, fonteDiaria);

        assertFalse(((SupplyReferenceKeyFigure) figurasSemanais.getFirst()).unavailablePeriods().containsKey(fimSemana));
        verify(gradeSemanal).addDadoDFUKeyFigurePadrao(location, material, fimSemana, figurasSemanais.getFirst(), 70d);

    }

    @Test
    void usesTheWeeklyOpeningForMonthlyComparisonWithoutTreatingItAsAClosingSnapshot() {

        LocalDateTime inicio = LocalDateTime.of(2026, 6, 1, 0, 0);
        LocalDateTime fimSemana = LocalDateTime.of(2026, 6, 7, 23, 59, 59);
        LocalDateTime fimMes = LocalDateTime.of(2026, 6, 30, 23, 59, 59);
        Calendario semanal = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(TamanhoBucket.SEMANAL, inicio, fimSemana);
        Calendario mensal = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(TamanhoBucket.MENSAL, inicio, fimMes);
        Location location = new Location("LOC");
        Material material = new Material("SKU");
        KeyFigureStandard abertura = new KeyFigureStandard(KeyFigureStandardEnum.ESTOQUE_BLOQUEADO_INICIAL);
        KeyFigureStandard fechamento = new KeyFigureStandard(KeyFigureStandardEnum.ESTOQUE_BLOQUEADO);

        KeyFigureProjection referencia = mock(KeyFigureProjection.class);
        when(referencia.getCalendario()).thenReturn(semanal);
        when(referencia.getKeyFiguresApresentadosEOrdenados()).thenReturn(List.of(abertura, fechamento));
        when(referencia.getDadosKeyFigure(abertura)).thenReturn(List.of(
                DFUDataKeyFigurePadrao.builder().location(location).produto(material).data(fimSemana)
                        .keyFigure(abertura).valor(12d).build()));
        when(referencia.getDadosKeyFigure(fechamento)).thenReturn(List.of(
                DFUDataKeyFigurePadrao.builder().location(location).produto(material).data(fimSemana)
                        .keyFigure(fechamento).valor(4d).build()));

        KeyFigureProjection principal = mock(KeyFigureProjection.class);
        List<KeyFigureInterface> figuras = new ArrayList<>();
        when(principal.getCalendario()).thenReturn(mensal);
        when(principal.getKeyFiguresApresentadosEOrdenados()).thenReturn(figuras);

        SupplyReferenceSeries.append(principal, referencia);

        SupplyReferenceKeyFigure estoqueAbertura = (SupplyReferenceKeyFigure) figuras.getFirst();
        SupplyReferenceKeyFigure estoqueFechamento = (SupplyReferenceKeyFigure) figuras.getLast();
        verify(principal).addDadoDFUKeyFigurePadrao(location, material, fimMes, estoqueAbertura, 12d);
        assertFalse(estoqueAbertura.unavailablePeriods().containsKey(fimMes));
        assertTrue(estoqueFechamento.unavailablePeriods().containsKey(fimMes));

    }

}
