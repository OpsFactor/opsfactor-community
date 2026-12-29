package com.opsfactor.community.capability.supplyplanning.service;

import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlan;
import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanningExecutionProfile;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.LocationProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.MaterialProjection;
import com.opsfactor.community.capability.demandplanning.demandplan.projection.DemandPlanningProjection;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjection;
import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjectionFactory;
import com.opsfactor.community.capability.supplyplanning.configuration.repository.PerfilExecucaoSupplyPlanRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.masterdata.calendar.profile.domain.SimpleCalendarProfile;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.Test;
import java.util.Optional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** O suporte usa a projeção da execução, dentro do escopo e da grade efetivos da etapa. */
class SupplySelloutProfileTest {

    private final SupplyPlan suporte = new SupplyPlan();
    private final DemandPlan plano = new DemandPlan();
    private final DemandPlanningProjection demanda = mock(DemandPlanningProjection.class);
    private final SupplyPlanExecutionProfile perfil = mock(SupplyPlanExecutionProfile.class);
    private final CadastroEParametrosProjection parametros = mock(CadastroEParametrosProjection.class);
    private final LocationProjection locais = mock(LocationProjection.class);
    private final MaterialProjection materiais = mock(MaterialProjection.class);
    private final SupplyNetworkProjection malha = mock(SupplyNetworkProjection.class);
    private final PoliticaEstoquesProjection politica = mock(PoliticaEstoquesProjection.class);
    private final Material produto = mock(Material.class);
    private final Location cliente = mock(Location.class);
    private final CalendarioSimples calendario = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
            Constantes.TamanhoBucket.DIARIO, LocalDateTime.of(2027, 1, 1, 0, 0),
            LocalDateTime.of(2027, 1, 2, 23, 59, 59));

    SupplySelloutProfileTest() {

        var cadastro = mock(DemandPlanningExecutionProfile.class);
        when(cadastro.getLocationsColaboracaoSellout()).thenReturn(Map.of("D", true, "Direto", false));
        plano.setPerfilExecucaoDemandPlan(cadastro);
        plano.setId(42L);
        suporte.setSelloutSupport(true);
        suporte.setDemandPlan(plano);
        suporte.setDemandaSellout(demanda);
        when(demanda.getDemandPlan()).thenReturn(plano);
        when(demanda.getCalendario()).thenReturn(calendario);
        when(parametros.getLocationPersistida("D")).thenReturn(cliente);
        when(locais.getLocationsAtivas()).thenReturn(Set.of(cliente));
        when(perfil.getConsideraEstoqueInicial()).thenReturn(true);
        when(perfil.getSalvaInventoryPlan()).thenReturn(true);
        when(parametros.isDfuAtiva(produto, cliente)).thenReturn(true);
        var origem = mock(Location.class);
        for (int periodo = 0; periodo < 2; periodo++) {
            when(malha.getLocationOrigemPrioritaria(Location.TipoLocation.INTERNA, null, cliente, produto,
                    calendario.getPrimeiraDataHorarioPeriodo(periodo), Set.of(cliente))).thenReturn(Optional.of(origem));
        }
        when(materiais.getMateriaisAtivos()).thenReturn(Set.of(produto));
        when(demanda.getMateriaisComPlanoNaLocation(cliente)).thenReturn(Set.of(produto));
        when(perfil.getUltimoPeriodoFuturoHorizonteAPartirPeriodoPresente(
                cliente, calendario, parametros)).thenReturn(calendario.getPosicaoPeriodoFinalFuturo());

    }

    /** Substitui só o motor pesado. O cabeçalho, a receita e a seleção do perfil são reais. */
    @Test
    void entregaProjecaoAoMotorSemRecarregarDemandaELiberaAoRetornar() throws Exception {

        var motor = new SupplyPlanService() {
            @Override
            public void executeSupplyPlan(SupplyPlan rodada, SupplyPlan referencia, SupplyPlanExecutionProfile selecionado,
                                          boolean novo, boolean requisicoes, boolean ordens) {

                assertTrue(novo);
                assertSame(perfil, selecionado);
                assertSame(demanda, rodada.getDemandaSellout());
                assertSame(plano, rodada.getDemandPlan());
                assertTrue(rodada.getSelloutSupport());
                rodada.setId(47L);

            }
        };
        var parametrosGlobais = new GlobalParameters();
        var fabrica = mock(CadastroEParametrosProjectionFactory.class);
        var perfis = mock(PerfilExecucaoSupplyPlanRepository.class);
        var versoes = mock(VersaoMalhaRepository.class);
        var versao = mock(SupplyNetworkVersion.class);
        var receita = new SimpleCalendarProfile("dias", Constantes.TamanhoBucket.DIARIO, 3);
        when(perfil.getModoExecucao()).thenReturn(SupplyPlanExecutionProfile.ModoExecucao.HEURISTICO);
        when(perfil.getPerfilCalendario()).thenReturn(receita);
        when(fabrica.getParametrosProjectionCompletoDeCache()).thenReturn(parametros);
        when(parametros.getParametrosGlobais()).thenReturn(parametrosGlobais);
        when(perfis.customFindById("perfil")).thenReturn(Optional.of(perfil));
        when(versoes.findById("rede")).thenReturn(Optional.of(versao));
        ReflectionTestUtils.setField(motor, "cadastroEParametrosProjectionFactory", fabrica);
        ReflectionTestUtils.setField(motor, "perfilExecucaoSupplyPlanRepository", perfis);
        ReflectionTestUtils.setField(motor, "versaoMalhaRepository", versoes);
        plano.setDataInicioPlano(LocalDateTime.of(2027, 1, 1, 0, 0));
        plano.setDescricao("Simulação");

        var resultado = motor.executarSuporteSellout(plano, "rede", "perfil", demanda);
        assertEquals(Long.valueOf(47), resultado.getId());
        assertEquals("Simulação - Sell-out Collaboration", resultado.getDescricao());
        assertNull(resultado.getDemandaSellout());
        assertSame(versao, resultado.getVersaoMalha());
        assertEquals(3, resultado.getCalendarioDoSupplyPlan(parametrosGlobais).getNumeroPeriodosFuturos());

    }

    private void validar() {

        SupplyPlanService.validarEscopoSellout(suporte, perfil, parametros, calendario, locais, materiais, malha);

    }

    @Test
    void validaSomenteClientesQueUsamEstoqueERejeitaCorteNoHorizonte() {

        assertDoesNotThrow(this::validar);
        verify(parametros, never()).getLocationPersistida("Direto");
        when(perfil.getUltimoPeriodoFuturoHorizonteAPartirPeriodoPresente(
                cliente, calendario, parametros)).thenReturn(calendario.getPosicaoPeriodoPresente());
        assertThrows(IllegalArgumentException.class, this::validar);

    }

    @Test
    void clienteOuMaterialForaDoEscopoNaoRepresentaExpedicaoZero() {

        when(materiais.getMateriaisAtivos()).thenReturn(Set.of());
        assertThrows(IllegalArgumentException.class, this::validar);
        when(locais.getLocationsAtivas()).thenReturn(Set.of());
        assertThrows(IllegalArgumentException.class, this::validar);

    }

    @Test
    void impedePropagacaoERecuperacaoDeDemandaSobreAProjecaoDeConsumo() {

        when(perfil.getLocationsClienteApenasPropagamDemanda()).thenReturn(true);
        assertThrows(IllegalArgumentException.class, this::validar);
        when(perfil.getLocationsClienteApenasPropagamDemanda()).thenReturn(false);
        when(perfil.getEnableDemandCatchUpFromPastSellout()).thenReturn(true);
        assertThrows(IllegalArgumentException.class, this::validar);

    }

    @Test
    void exigeSaldoDeAberturaERotaInternaNoEscopoDaEtapa() {

        when(perfil.getSalvaInventoryPlan()).thenReturn(false);
        assertThrows(IllegalArgumentException.class, this::validar);
        when(perfil.getSalvaInventoryPlan()).thenReturn(true);
        when(perfil.getConsideraEstoqueInicial()).thenReturn(false);
        assertThrows(IllegalArgumentException.class, this::validar);
        when(perfil.getConsideraEstoqueInicial()).thenReturn(true);
        when(malha.getLocationOrigemPrioritaria(Location.TipoLocation.INTERNA, null, cliente, produto,
                calendario.getPrimeiraDataHorarioPeriodo(1), Set.of(cliente))).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, this::validar);

    }

    @Test
    void distingueCarteiraExclusivaJanelaParcialEMtoComForecast() {

        when(perfil.getModeloMajoracaoDemandaDiretaProjecaoEstoque(cliente))
                .thenReturn(SupplyPlanExecutionProfile.ModeloMajoracaoDemandaDireta.SOMENTE_PEDIDOS_CLIENTES);
        assertThrows(IllegalArgumentException.class, () ->
                SupplyPlanService.validarUsoConsumo(perfil, politica, calendario, cliente, produto, 1));
        when(perfil.getModeloMajoracaoDemandaDiretaProjecaoEstoque(cliente))
                .thenReturn(SupplyPlanExecutionProfile.ModeloMajoracaoDemandaDireta.CARTEIRA_EM_HORIZONTE_FIXO);
        when(perfil.getHorizonteCarteiraComoForecastDias(cliente)).thenReturn(1);
        assertThrows(IllegalArgumentException.class, () ->
                SupplyPlanService.validarUsoConsumo(perfil, politica, calendario, cliente, produto, 0));
        SupplyPlanService.validarUsoConsumo(perfil, politica, calendario, cliente, produto, 1);

        when(politica.getSNPModeloOperacional(1, produto, cliente)).thenReturn(Constantes.SNPModeloOperacional.MTO);
        assertThrows(IllegalArgumentException.class, () ->
                SupplyPlanService.validarUsoConsumo(perfil, politica, calendario, cliente, produto, 1));
        when(perfil.getConsideraForecastParaMto()).thenReturn(true);
        SupplyPlanService.validarUsoConsumo(perfil, politica, calendario, cliente, produto, 1);

    }

    @Test
    void impedeReexecucaoSemFotografiaEProjecaoDeOutroPlano() {

        suporte.setDemandaSellout(null);
        assertThrows(IllegalArgumentException.class, this::validar);
        DemandPlan outro = new DemandPlan();
        outro.setId(43L);
        assertThrows(IllegalArgumentException.class,
                () -> new SupplyPlanService().executarSuporteSellout(outro, "rede", "perfil", demanda));

    }

}
