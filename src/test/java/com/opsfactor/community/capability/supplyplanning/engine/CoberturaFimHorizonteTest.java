package com.opsfactor.community.capability.supplyplanning.engine;

import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class CoberturaFimHorizonteTest {

    /** Dois meses de tamanhos distintos, inclusive o mês sem movimento. */
    @Test
    void completaApenasOsDiasFaltantesComAMediaDoHorizonte() {

        var janeiro = LocalDateTime.of(2026, 1, 1, 0, 0);
        var calendario = CalendarioSimples.criaCalendarioDeDatas(
                Constantes.TamanhoBucket.MENSAL, janeiro, janeiro, janeiro.plusMonths(1));
        int fim = calendario.getPosicaoPeriodoFinalFuturo();
        var referencia = new CoberturaFimHorizonte(calendario, periodo -> periodo == fim ? 590 : 0);

        assertEquals(0, referencia.complemento(fim - 1, 28));
        assertEquals(25, referencia.complemento(fim - 1, 30.5), 1e-9);
        assertEquals(305, referencia.complemento(fim, 30.5), 1e-9);
        assertEquals(10, referencia.complemento(fim - 2, 60), 1e-9);

    }

    @Test
    void distinguePlanoSemMovimentoDeQuantidadeInvalida() {

        var hoje = LocalDateTime.of(2026, 1, 1, 0, 0);
        var calendario = CalendarioSimples.criaCalendarioDeDatas(
                Constantes.TamanhoBucket.DIARIO, hoje, hoje, hoje);
        var referencia = new CoberturaFimHorizonte(calendario, periodo -> 0);
        assertEquals(0, referencia.complemento(calendario.getPosicaoPeriodoFinalFuturo(), 4));
        assertThrows(IllegalStateException.class, () -> new CoberturaFimHorizonte(calendario, periodo -> Double.NaN));

    }
}
