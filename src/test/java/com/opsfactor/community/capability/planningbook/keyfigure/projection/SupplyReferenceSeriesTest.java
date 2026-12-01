package com.opsfactor.community.capability.planningbook.keyfigure.projection;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.EditMode;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureInterface;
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
    void distributesMonthlyReferenceFlowButKeepsStockAtTheMatchingClose() {

        LocalDateTime aprilStart = LocalDateTime.of(2026, 4, 1, 0, 0);
        LocalDateTime aprilEnd = LocalDateTime.of(2026, 4, 30, 23, 59, 59);
        LocalDateTime mayEnd = LocalDateTime.of(2026, 5, 1, 23, 59, 59);
        Calendario dailyCalendar = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                TamanhoBucket.DIARIO, aprilStart.minusDays(1), mayEnd);
        Calendario monthlyCalendar = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                TamanhoBucket.MENSAL, aprilStart, aprilEnd);
        Location location = new Location("LOC-1");
        Produto material = new Produto("MAT-1");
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

}
