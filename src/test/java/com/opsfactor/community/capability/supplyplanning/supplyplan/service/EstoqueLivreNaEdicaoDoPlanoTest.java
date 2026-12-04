package com.opsfactor.community.capability.supplyplanning.supplyplan.service;

import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.MaterialProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnidadeMedida;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.PerfilExecucaoSupplyPlan;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanLinha;
import com.opsfactor.community.capability.supplyplanning.service.spi.SupplyPlanHeuristicDemandRestrictionSpi;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.DemandaDiretaConsideradaProjection;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes.TamanhoBucket;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static com.opsfactor.community.platform.utility.Constantes.FirmePlanejado.PLANEJADO;
import static com.opsfactor.community.platform.utility.Constantes.TipoPlano.PLANO_TRABALHO;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EstoqueLivreNaEdicaoDoPlanoTest {

    @Test
    void appliesOnlyThePlannedMovementDeltaAndKeepsTheExistingCommitmentShortage() {
        var projection = mock(SupplyPlanningProjection.class);
        var plano = mock(SupplyPlan.class);
        var local = new Location("PLANT");
        var material = new Produto("SKU");
        var unidade = new UnidadeMedida("EA");
        var materiais = mock(MaterialProjection.class);
        var cadastro = mock(CadastroEParametrosProjection.class);
        var perfil = mock(PerfilExecucaoSupplyPlan.class);
        var demanda = mock(DemandaDiretaConsideradaProjection.class);
        var carteira = mock(SupplyPlanHeuristicDemandRestrictionSpi.class);
        var abertura = new InventoryPlanLinha();
        abertura.registraEstoqueEmpenhado(60.0, 0.0);
        var janeiro = LocalDateTime.of(2026, 1, 1, 0, 0);
        var calendario = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                TamanhoBucket.MENSAL, janeiro, janeiro.plusMonths(2).minusSeconds(1));

        when(projection.getSupplyPlan()).thenReturn(plano);
        when(plano.getOrderLineSnapshotAvailable()).thenReturn(true);
        when(projection.getCalendario()).thenReturn(calendario);
        when(projection.getLocation()).thenReturn(local);
        when(projection.getMaterialProjection()).thenReturn(materiais);
        when(materiais.getMateriaisAtivos()).thenReturn(Set.of(material));
        when(projection.getCadastroEParametrosProjection()).thenReturn(cadastro);
        when(cadastro.getSNPUnidadeMedidaPadrao(material, local)).thenReturn(unidade);
        when(projection.getPerfilExecucaoSupplyPlanConsiderado()).thenReturn(perfil);
        when(perfil.getPermiteBacklogDemanda()).thenReturn(false);
        when(projection.getInventoryPlanLinha(-1, material)).thenReturn(Optional.of(abertura));
        when(projection.getDemandaDiretaConsideradaProjection()).thenReturn(demanda);
        when(projection.getRestricaoDemandaAdicional()).thenReturn(carteira);
        when(carteira.getConsumoAdicional(projection, 0, material, PLANO_TRABALHO, unidade)).thenReturn(48.0);
        when(projection.getQuantidadeProductionPlan(0, material, PLANO_TRABALHO, PLANEJADO, unidade)).thenReturn(5.0, 8.0);
        when(projection.getQuantidadeLiberacaoEstoqueBloqueado(1, material, unidade)).thenReturn(3.0);
        when(projection.getQuantidadeEstoqueProjetado(0, material, PLANO_TRABALHO, unidade)).thenReturn(-12.0);
        when(projection.getQuantidadeEstoqueProjetado(1, material, PLANO_TRABALHO, unidade)).thenReturn(-9.0);

        var antes = EstoqueLivreNaEdicaoDoPlano.captura(projection, PLANO_TRABALHO);
        EstoqueLivreNaEdicaoDoPlano.atualiza(projection, PLANO_TRABALHO, antes);

        verify(projection).setQuantidadeEstoqueProjetado(0, material, -9.0, unidade, PLANO_TRABALHO);
        verify(projection).setQuantidadeEstoqueProjetado(1, material, -6.0, unidade, PLANO_TRABALHO);
    }
}
