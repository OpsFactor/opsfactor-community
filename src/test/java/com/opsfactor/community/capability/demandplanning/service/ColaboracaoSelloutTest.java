package com.opsfactor.community.capability.demandplanning.service;
import com.opsfactor.community.capability.demandplanning.demandplan.projection.DemandPlanningProjection;
import org.mockito.ArgumentCaptor;
import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanningExecutionProfile;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlan;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlanItem;
import com.opsfactor.community.capability.supplyplanning.service.SelloutSupplyService;
import com.opsfactor.community.capability.supplyplanning.service.SelloutSupplyService.Consumo;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ColaboracaoSelloutTest {

    private final DemandPlan plano = mock(DemandPlan.class);
    private final Material produto = mock(Material.class);
    private final UnitOfMeasure unidade = mock(UnitOfMeasure.class);
    private final SelloutSupplyService supply = mock(SelloutSupplyService.class);
    private final Location cliente = cliente("A");

    private static Location cliente(String id) {

        Location location = mock(Location.class);
        when(location.getId()).thenReturn(id);
        when(location.getTipoLocation()).thenReturn(Location.TipoLocation.CLIENTE_FINAL);
        return location;

    }

    private static DemandPlanningExecutionProfile perfil(boolean estoque) {

        DemandPlanningExecutionProfile perfil = new DemandPlanningExecutionProfile();
        perfil.setExecutarPlanejamentoColaborativo(true);
        perfil.setGerarColaboracaoSellout(true);
        perfil.setProjetarSellinComEstoque(estoque);
        perfil.setLocationsColaboracaoSellout(Map.of("A", true, "B", false));
        return perfil;

    }

    private DemandPlanItem linha(Location local, double baseline) {

        DemandPlanItem linha = new DemandPlanItem(new DemandPlanItem.DemandPlanItemKey(
                plano, local, produto, LocalDateTime.of(2027, 1, 31, 23, 59)));
        linha.setUnidadeMedida(unidade);
        linha.setQuantidadeBaseline(baseline);
        return linha;

    }


    @Test
    void perfilRecebeConsumoEConcorrenciaSemAlterarBaselineNemReaplicarAjuste() {

        var configuracao = perfil(true);
        configuracao.setPerfilSupplySelloutId("SP");
        var colaboracao = new ColaboracaoSellout(configuracao);
        var original = linha(cliente, 100);
        var concorrente = linha(cliente("OUTRO"), 60);
        concorrente.setQuantidadeAjusteDemanda(5.0);
        concorrente.setQuantidadeAjusteSellout(200.0);
        var linhas = List.of(original, concorrente);
        colaboracao.conciliar(linhas, List.of(linha(cliente, 120)), null);
        var demanda = mock(DemandPlanningProjection.class);
        colaboracao.capturarDemanda(demanda, linhas, null);
        var entradas = ArgumentCaptor.forClass(DemandPlanItem.class);
        verify(demanda, times(2)).addDemandPlanItem(entradas.capture());
        assertEquals(120, entradas.getAllValues().getFirst().getQuantidadeTotal());
        assertEquals(65, entradas.getAllValues().getLast().getQuantidadeTotal());
        var consumo = new Consumo(cliente, produto, original.getDataReferencia(), unidade, 120);
        when(supply.projetarRestrito(plano, List.of(consumo), "SP", demanda)).thenReturn(Map.of(consumo, 75.0));
        for (int i = 0; i < 2; i++) {
            assertEquals(List.of(original), colaboracao.projetar(plano, supply, demanda));
            assertEquals(100, original.getQuantidadeBaseline());
            assertEquals(-25, original.getQuantidadeAjusteSellout());
        }
        assertEquals(200, concorrente.getQuantidadeAjusteSellout());
        verify(supply, never()).projetar(any(), anyList());

    }

    @Test
    void substituiSomenteFolhaSelecionadaSemAcumularOuPerderAjustesManuais() {

        var colaboracao = new ColaboracaoSellout(perfil(false));
        var original = linha(cliente, 100);
        original.setQuantidadeAjusteDemanda(7.0);
        original.setQuantidadeUplift(4.0);
        var externo = linha(cliente("C"), 35);
        for (int rodada = 0; rodada < 2; rodada++) {
            colaboracao.conciliar(List.of(original, externo), List.of(linha(cliente, 80), linha(externo.getLocation(), 15)), null);
        }
        assertEquals(100, original.getQuantidadeBaseline());
        assertEquals(-20, original.getQuantidadeAjusteSellout());
        assertEquals(91, original.getQuantidadeTotal());
        assertEquals(35, externo.getQuantidadeTotal());
        assertTrue(colaboracao.projetar(plano, supply, null).isEmpty());
        verifyNoInteractions(supply);

    }

    @Test
    void executaUmSuporteSomenteParaClientesComEstoque() {

        var colaboracao = new ColaboracaoSellout(perfil(true));
        var direto = cliente("B");
        var original = linha(cliente, 100);
        var outra = linha(direto, 25);
        colaboracao.conciliar(List.of(original, outra), List.of(linha(cliente, 120), linha(direto, 40)), null);
        Consumo consumo = new Consumo(cliente, produto, original.getDataReferencia(), unidade, 120);
        when(supply.projetar(plano, List.of(consumo))).thenReturn(Map.of(consumo, 90.0));
        assertEquals(List.of(original), colaboracao.projetar(plano, supply, null));
        assertEquals(-10, original.getQuantidadeAjusteSellout());
        assertEquals(90, original.getQuantidadeTotal());
        assertEquals(15, outra.getQuantidadeAjusteSellout());
        verify(supply).projetar(plano, List.of(consumo));

    }

    @Test
    void distingueAusenciaDeHistoricoDePrevisaoZero() {

        var colaboracao = new ColaboracaoSellout(perfil(false));
        var original = linha(cliente, 100);
        assertThrows(IllegalStateException.class, () -> colaboracao.conciliar(List.of(original), List.of(), null));
        colaboracao.conciliar(List.of(original), List.of(linha(cliente, 0)), null);
        assertEquals(-100, original.getQuantidadeAjusteSellout());
        assertEquals(0, original.getQuantidadeTotalAtendida());
        assertEquals(0, original.getQuantidadeTotal());

    }

    @Test
    void admiteVendaExclusivaDoCanalSemInventarBaseline() {

        var colaboracao = new ColaboracaoSellout(perfil(false));
        List<DemandPlanItem> originais = new ArrayList<>();
        colaboracao.conciliar(originais, List.of(linha(cliente, 32)), null);
        assertEquals(0, originais.getFirst().getQuantidadeBaseline());
        assertEquals(32, originais.getFirst().getQuantidadeAjusteSellout());

    }

    @Test
    void perfilAntigoOuInativoNaoIniciaColaboracao() {

        assertTrue(new ColaboracaoSellout(new DemandPlanningExecutionProfile()).clientes().isEmpty());
        var perfil = perfil(true);
        perfil.setExecutarPlanejamentoColaborativo(false);
        assertTrue(new ColaboracaoSellout(perfil).clientes().isEmpty());

    }

}
