package com.opsfactor.community.capability.supplyplanning.service;

import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.DemandaDiretaConsideradaProjection;
import com.opsfactor.community.capability.demandplanning.demandplan.projection.DemandPlanningProjection;
import com.opsfactor.community.capability.supplyplanning.distributionplan.repository.DistributionPlanItemRepository;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import com.opsfactor.community.capability.supplyplanning.service.SelloutSupplyService.Consumo;
import com.opsfactor.community.capability.supplyplanning.service.SelloutSupplyService.Recebimento;
import com.opsfactor.community.capability.supplyplanning.service.SelloutSupplyService.Saldo;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.*;

import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlan;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjectionFactory;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjectionFactory;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.ConsideredDirectDemandItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.transactionaldata.inventory.stock.projection.EstoqueProjectionFactory;
import com.opsfactor.community.capability.transactionaldata.common.aggregation.projection.AggregatedByLocationMaterialUOM;
import com.opsfactor.community.capability.transactionaldata.inventory.stock.projection.EstoqueProjectionLocationProduto;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjection;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** A reposição é incremental. A colaboração inclui também as expedições firmes pendentes. */
class SelloutSupplyServiceTest {

    private final LocalDateTime inicio = LocalDateTime.of(2027, 1, 1, 0, 0);
    private final CalendarioSimples calendario = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
            Constantes.TamanhoBucket.MENSAL, inicio, inicio.plusMonths(2));
    private final Material material = mock(Material.class);
    private final UnitOfMeasure unidade = mock(UnitOfMeasure.class);
    private final Location cliente = mock(Location.class);
    private final Location origem = mock(Location.class);

    private Consumo consumo(int periodo, double quantidade) {

        when(cliente.getTipoLocation()).thenReturn(Location.TipoLocation.CLIENTE_FINAL);
        return new Consumo(cliente, material, inicio.plusMonths(periodo), unidade, quantidade);

    }

    @Test
    void reconciliaCadaMesMesmoQuandoOTotalDoHorizonteNaoMuda() {

        var demanda = mock(DemandPlanningProjection.class);
        when(demanda.getCalendario()).thenReturn(calendario);
        when(demanda.getValorDemandPlanItem(0, cliente, material, Constantes.TipoDemanda.BASELINE,
                Constantes.TipoPlano.PLANO_IRRESTRITO, unidade)).thenReturn(100.0);
        when(demanda.getValorDemandPlanItem(1, cliente, material, Constantes.TipoDemanda.BASELINE,
                Constantes.TipoPlano.PLANO_IRRESTRITO, unidade)).thenReturn(40.0);

        var supply = mock(DemandaDiretaConsideradaProjection.class);
        var primeira = mock(ConsideredDirectDemandItem.class);
        var segunda = mock(ConsideredDirectDemandItem.class);
        var terceira = mock(ConsideredDirectDemandItem.class);
        when(primeira.getDataReferencia()).thenReturn(inicio.plusDays(1));
        when(segunda.getDataReferencia()).thenReturn(inicio.plusMonths(1).minusSeconds(1));
        when(terceira.getDataReferencia()).thenReturn(inicio.plusMonths(1));
        when(primeira.getQuantidadePlanoDemandaOriginal()).thenReturn(20.0);
        when(segunda.getQuantidadePlanoDemandaOriginal()).thenReturn(80.0);
        when(terceira.getQuantidadePlanoDemandaOriginal()).thenReturn(40.0);
        when(supply.getDemandaDiretaConsideradaLinha(cliente, material)).thenReturn(List.of(primeira, segunda, terceira));
        SelloutSupplyService.validarConsumoDistribuido(demanda, supply, cliente, material, unidade);

        when(segunda.getQuantidadePlanoDemandaOriginal()).thenReturn(79.0);
        when(terceira.getQuantidadePlanoDemandaOriginal()).thenReturn(41.0);
        assertThrows(IllegalArgumentException.class,
                () -> SelloutSupplyService.validarConsumoDistribuido(demanda, supply, cliente, material, unidade));

    }


    @Test
    void aceitaAberturaEmDiasMasExigeCoberturaAteOFimDeCadaMes() {

        var diario = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.DIARIO, inicio, inicio.plusMonths(3).minusDays(1));
        SelloutSupplyService.validarCalendarios(calendario, calendario);
        SelloutSupplyService.validarCalendarios(calendario, diario);
        assertThrows(IllegalArgumentException.class, () -> SelloutSupplyService.validarCalendarios(diario, calendario));
        var curto = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.DIARIO, inicio, inicio.plusMonths(3).minusDays(2));
        assertThrows(IllegalArgumentException.class, () -> SelloutSupplyService.validarCalendarios(calendario, curto));
        var deslocado = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.MENSAL, inicio.plusMonths(1), inicio.plusMonths(3));
        assertThrows(IllegalArgumentException.class, () -> SelloutSupplyService.validarCalendarios(calendario, deslocado));

    }

    @Test
    void rejeitaSemanaQueCruzaMesMesmoComInicioAlinhado() {

        LocalDateTime segunda = LocalDateTime.of(2027, 3, 1, 0, 0);
        var mensal = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.MENSAL, segunda, segunda.plusMonths(1));
        var semanal = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                Constantes.TamanhoBucket.SEMANAL, segunda, segunda.plusMonths(2));
        assertThrows(IllegalArgumentException.class, () -> SelloutSupplyService.validarCalendarios(mensal, semanal));

    }

    @Test
    @SuppressWarnings("unchecked")
    void executaPerfilUmaVezESomaSomenteExpedicoesRestritasNaUnidadeDoCliente() throws Exception {

        var plano = mock(DemandPlan.class, RETURNS_DEEP_STUBS);
        when(plano.getId()).thenReturn(5L);
        when(plano.getDataInicioPlano()).thenReturn(inicio);
        when(plano.getDataFimPlano()).thenReturn(calendario.getDataHorarioFinal());
        when(plano.getHorarioGeracao()).thenReturn(inicio);
        when(plano.getDescricao()).thenReturn("DP");
        when(plano.getTamanhoBucket()).thenReturn(Constantes.TamanhoBucket.MENSAL);
        when(plano.getPerfilExecucaoDemandPlan().getVersaoMalhaSelloutId()).thenReturn(null);
        var versoes = mock(VersaoMalhaRepository.class);
        var versao = mock(SupplyNetworkVersion.class);
        when(versao.getId()).thenReturn("NET");
        when(versoes.findAll()).thenReturn(List.of(versao));
        var malhas = mock(SupplyNetworkProjectionFactory.class);
        var malha = mock(SupplyNetworkProjection.class, RETURNS_DEEP_STUBS);
        when(malhas.getSupplyNetworkProjection(versao.getId())).thenReturn(malha);
        var parametros = malha.getCadastroEParametrosProjection();
        var conversao = malha.getConversaoUnidadeMedidaProjection();
        when(plano.getCalendarioDoDemandPlanSemHistorico(parametros)).thenReturn(calendario);
        when(conversao.getConversaoParaUnidadeDestino(material, unidade, unidade)).thenReturn(1.0);
        var estoques = mock(EstoqueProjectionFactory.class);
        var estoque = mock(EstoqueProjectionLocationProduto.class);
        var cadastro = mock(AggregatedByLocationMaterialUOM.class);
        when(estoque.getEstoques(cliente, material)).thenReturn(Set.of(cadastro));
        when(estoques.getEstoqueProjectionLocationProduto(inicio, Set.of(cliente), Set.of(material),
                conversao, parametros, parametros.getParametrosGlobais().getUnidadeMedidaPadraoSNP())).thenReturn(estoque);
        var entidade = mock(EntityManager.class);
        TypedQuery<Long> consulta = mock(TypedQuery.class);
        when(entidade.createQuery(contains("s.selloutSupport = true"), eq(Long.class))).thenReturn(consulta);
        when(consulta.setParameter("id", 5L)).thenReturn(consulta);
        when(consulta.getResultList()).thenReturn(List.of());
        var motor = mock(SupplyPlanService.class);
        ObjectProvider<SupplyPlanService> motores = mock(ObjectProvider.class);
        when(motores.getObject()).thenReturn(motor);
        var demanda = mock(DemandPlanningProjection.class);
        var suporte = mock(SupplyPlan.class);
        when(motor.executarSuporteSellout(plano, "NET", "SP", demanda)).thenReturn(suporte);
        var movimentos = mock(DistributionPlanItemRepository.class);
        var servico = new SelloutSupplyService(malhas, versoes, estoques, mock(PoliticaEstoquesProjectionFactory.class), entidade,
                motores, mock(ObjectProvider.class), movimentos);
        var janeiro = consumo(0, 120);
        var fevereiro = consumo(1, 50);
        var marco = consumo(2, 10);
        var caixa = mock(UnitOfMeasure.class);
        when(conversao.getConversaoParaUnidadeDestino(material, caixa, unidade)).thenReturn(10.0);
        when(origem.getTipoLocation()).thenReturn(Location.TipoLocation.INTERNA);
        var outraOrigem = mock(Location.class);
        when(outraOrigem.getTipoLocation()).thenReturn(Location.TipoLocation.INTERNA);
        var primeiro = movimento(origem, inicio.plusDays(30), caixa, 1, 5);
        when(primeiro.getDataRecebimento()).thenReturn(inicio.plusMonths(1));
        var segundo = movimento(outraOrigem, inicio.plusDays(30), unidade, 10, 5);
        var terceiro = movimento(origem, inicio.plusMonths(1), unidade, 0, 9);
        var anterior = movimento(origem, inicio.minusDays(1), unidade, 200, 0);
        var interno = movimento(origem, inicio, unidade, 0, 100);
        when(interno.getLocationDestino()).thenReturn(outraOrigem);
        when(movimentos.customFindBySupplyPlanELocationsOrigemDestinoDeListaEMateriaisDeLista(
                suporte, Set.of(cliente), Set.of(material))).thenReturn(List.of(primeiro, segundo, terceiro, anterior, interno));

        var resultado = servico.projetarRestrito(plano, List.of(marco, janeiro, fevereiro), "SP", demanda);
        assertEquals(Map.of(janeiro, 75.0, fevereiro, 9.0, marco, 0.0), resultado);
        verify(motor).executarSuporteSellout(plano, "NET", "SP", demanda);
        verify(entidade, never()).persist(any());
        when(conversao.getConversaoParaUnidadeDestino(material, caixa, unidade)).thenReturn(Double.NaN);
        assertThrows(IllegalStateException.class, () -> SelloutSupplyService.reconciliarExpedicoes(
                Map.of(new SelloutSupplyService.Par(cliente, material), List.of(janeiro, fevereiro, marco)),
                calendario, List.of(primeiro), conversao));

    }

    private DistributionPlanItem movimento(Location fonte, LocalDateTime data, UnitOfMeasure medida, double firme, double planejada) {

        var linha = mock(DistributionPlanItem.class);
        when(linha.getLocationOrigem()).thenReturn(fonte);
        when(linha.getLocationDestino()).thenReturn(cliente);
        when(linha.getProduto()).thenReturn(material);
        when(linha.getDataExpedicao()).thenReturn(data);
        when(linha.getUnidadeMedida(any())).thenReturn(medida);
        when(linha.getQuantidadeOrdemFirmeRestrita()).thenReturn(firme);
        when(linha.getQuantidadeOrdemPlanejadaRestrita()).thenReturn(planejada);
        when(linha.getQuantidadeOrdemFirmeIrrestrita()).thenReturn(900.0);
        when(linha.getQuantidadeRemessaEmTransito()).thenReturn(300.0);
        return linha;

    }


    @Test
    void carregaSaldoEntreMesesSemReporExcesso() {

        var serie = List.of(consumo(0, 120), consumo(1, 130), consumo(2, 140));
        var resultado = SelloutSupplyService.calcular(serie, calendario, 250, new double[]{50, 50, 50}, List.of());
        assertEquals(List.of(new Saldo(0, 130, 0), new Saldo(50, 50, 50), new Saldo(140, 50, 140)), resultado);

    }

    @Test
    void deduzTransitoECarteiraMasIncluiSomenteFirmesNaoExpedidasNoSellin() {

        var serie = List.of(consumo(0, 120), consumo(1, 130), consumo(2, 140));
        var movimentos = List.of(new Recebimento(origem, inicio.minusDays(5), 0, 10, true, false),
                new Recebimento(origem, inicio, 0, 20, false, true),
                new Recebimento(origem, inicio, 0, 10, false, false));
        var resultado = SelloutSupplyService.calcular(serie, calendario, 40, new double[]{20, 20, 20}, movimentos);
        assertEquals(new Saldo(60, 20, 90), resultado.getFirst());
        assertEquals(new Saldo(130, 20, 130), resultado.get(1));

    }

    @Test
    void respeitaDatasDistintasEExpedicaoComRecebimentoAposHorizonte() {

        var serie = List.of(consumo(0, 0), consumo(1, 40), consumo(2, 50));
        var movimentos = List.of(new Recebimento(origem, inicio, 1, 50, false, false),
                new Recebimento(origem, inicio.plusMonths(2), 3, 30, false, false));
        var resultado = SelloutSupplyService.calcular(serie, calendario, 0, new double[3], movimentos);
        assertEquals(List.of(new Saldo(0, 0, 50), new Saldo(0, 10, 0), new Saldo(40, 0, 70)), resultado);
        assertEquals(inicio.plusMonths(3), calendario.getPrimeiraDataHorarioPeriodo(3));

    }

    @Test
    void coberturaUsaDuracaoRealDosMesesEApenasOHorizonteDisponivel() {

        var serie = List.of(consumo(0, 200), consumo(1, 280), consumo(2, 620));
        assertEquals(140, SelloutSupplyService.cobertura(serie, calendario, 0, 14), 1e-9);
        assertEquals(320, SelloutSupplyService.cobertura(serie, calendario, 0, 30), 1e-9);
        assertEquals(620, SelloutSupplyService.cobertura(serie, calendario, 1, 90), 1e-9);
        assertEquals(0, SelloutSupplyService.cobertura(serie, calendario, 2, 30), 1e-9);

    }

    /** Exercita a orquestração real, inclusive a persistência, com as fontes de dados isoladas. */
    @Test
    @SuppressWarnings("unchecked")
    void gravaSomenteUmPlanoAuxiliarComEstoqueDemandaEDistribuicao() {

        var plano = mock(DemandPlan.class, RETURNS_DEEP_STUBS);
        when(plano.getId()).thenReturn(5L);
        when(plano.getDataInicioPlano()).thenReturn(inicio);
        when(plano.getDataFimPlano()).thenReturn(calendario.getDataHorarioFinal());
        when(plano.getHorarioGeracao()).thenReturn(inicio);
        when(plano.getDescricao()).thenReturn("DP");
        when(plano.getTamanhoBucket()).thenReturn(Constantes.TamanhoBucket.MENSAL);
        when(plano.getPerfilExecucaoDemandPlan().getVersaoMalhaSelloutId()).thenReturn(null);
        var versoes = mock(VersaoMalhaRepository.class);
        var versao = mock(SupplyNetworkVersion.class);
        when(versoes.findAll()).thenReturn(List.of(versao));
        var malhas = mock(SupplyNetworkProjectionFactory.class);
        var malha = mock(SupplyNetworkProjection.class, RETURNS_DEEP_STUBS);
        when(malhas.getSupplyNetworkProjection(versao.getId())).thenReturn(malha);
        var parametros = malha.getCadastroEParametrosProjection();
        var conversao = malha.getConversaoUnidadeMedidaProjection();
        when(plano.getCalendarioDoDemandPlanSemHistorico(parametros)).thenReturn(calendario);
        when(conversao.getConversaoParaUnidadeDestino(material, unidade, unidade)).thenReturn(1.0);
        when(malha.getLocationOrigemPrioritaria(eq(Location.TipoLocation.INTERNA), eq(versao),
                eq(cliente), eq(material), any(LocalDateTime.class), isNull())).thenReturn(Optional.of(origem));
        var politicas = mock(PoliticaEstoquesProjectionFactory.class);
        var politica = mock(PoliticaEstoquesProjection.class);
        when(politicas.getPoliticaEstoquesProjection(calendario, parametros)).thenReturn(politica);
        when(parametros.getSNPUnidadeMedidaPadrao(material, cliente)).thenReturn(unidade);
        when(politica.getSNPEstoqueSegurancaDrpOuTargetKanban(0, material, cliente)).thenReturn(20.0);
        when(politica.getSNPModeloCalculoSafetyStock(0, material, cliente))
                .thenReturn(Constantes.SNPCalculoSafetyStock.QUANTITY);

        var estoques = mock(EstoqueProjectionFactory.class);
        var estoque = mock(EstoqueProjectionLocationProduto.class);
        var cadastro = mock(AggregatedByLocationMaterialUOM.class);
        when(cadastro.getTotalQuantity()).thenReturn(50.0);
        when(cadastro.getUom()).thenReturn(unidade);
        when(estoque.getEstoques(cliente, material)).thenReturn(Set.of(cadastro));
        when(estoques.getEstoqueProjectionLocationProduto(inicio, Set.of(cliente), Set.of(material),
                conversao, parametros, parametros.getParametrosGlobais().getUnidadeMedidaPadraoSNP())).thenReturn(estoque);

        var entidade = mock(EntityManager.class);
        TypedQuery<Long> consulta = mock(TypedQuery.class);
        when(entidade.createQuery(contains("s.selloutSupport = true"), eq(Long.class))).thenReturn(consulta);
        when(consulta.setParameter("id", 5L)).thenReturn(consulta);
        when(consulta.getResultList()).thenReturn(List.of());
        ObjectProvider<SelloutSupplyService.FonteRecebimentos> fontes = mock(ObjectProvider.class);
        var fonte = mock(SelloutSupplyService.FonteRecebimentos.class);
        when(fontes.getObject()).thenReturn(fonte);
        var par = new SelloutSupplyService.Par(cliente, material);
        when(fonte.carregar(malha, versao, calendario, Set.of(cliente), Set.of(material), Map.of(par, unidade)))
                .thenReturn(Map.of(par, List.of(new Recebimento(origem, inicio, 0, 30, false, false))));
        var servico = new SelloutSupplyService(malhas, versoes, estoques, politicas, entidade, mock(ObjectProvider.class), fontes, mock(DistributionPlanItemRepository.class));
        var primeiro = consumo(0, 120);
        var segundo = consumo(1, 0);
        var terceiro = consumo(2, 0);
        var resultado = servico.projetar(plano, List.of(terceiro, primeiro, segundo));
        assertEquals(Map.of(primeiro, 90.0, segundo, 0.0, terceiro, 0.0), resultado);

        var planoGravado = ArgumentCaptor.forClass(SupplyPlan.class);
        verify(entidade).persist(planoGravado.capture());
        SupplyPlan suporte = planoGravado.getValue();
        assertSame(plano, suporte.getDemandPlan());
        assertTrue(suporte.getSelloutSupport());
        assertEquals("DP - Sell-out Collaboration", suporte.getDescricao());
        assertEquals(3, suporte.getCalendarioDoSupplyPlanParaLocation(parametros, cliente).getNumeroPeriodosFuturos());
        verify(entidade, times(4)).persist(any(InventoryPlanItem.class));
        verify(entidade, times(3)).persist(any(ConsideredDirectDemandItem.class));
        var distribuicao = ArgumentCaptor.forClass(DistributionPlanItem.class);
        verify(entidade, times(2)).persist(distribuicao.capture());
        assertEquals(60, distribuicao.getAllValues().stream().mapToDouble(
                DistributionPlanItem::getQuantidadeOrdemPlanejadaIrrestrita).sum());
        assertEquals(30, distribuicao.getAllValues().stream().mapToDouble(
                DistributionPlanItem::getQuantidadeOrdemFirmeIrrestrita).sum());

    }

    @Test
    void recusaLacunaDuplicidadeEQuantidadeInvalida() {

        var primeiro = consumo(0, 1);
        var ultimo = consumo(2, 1);
        SelloutSupplyService.validarHorizonte(List.of(primeiro, consumo(1, 0), ultimo), calendario);
        assertThrows(IllegalArgumentException.class,
                () -> SelloutSupplyService.validarHorizonte(List.of(primeiro, ultimo), calendario));
        assertThrows(IllegalArgumentException.class,
                () -> SelloutSupplyService.validarHorizonte(List.of(primeiro, primeiro, ultimo), calendario));
        assertThrows(IllegalArgumentException.class, () -> consumo(0, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> consumo(0, -1));

    }

}
