package com.opsfactor.community.capability.supplyplanning.service;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.productionplan.domain.ProductionPlanItem;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;

import static com.opsfactor.community.platform.utility.Constantes.FirmePlanejado.*;
import static com.opsfactor.community.platform.utility.Constantes.TipoPlano.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Cada indicação de plano precisa selecionar os dois componentes da mesma fotografia. */
class SupplyWorkingPlanTest {

    @Test
    void distribuicaoMantemFirmePlanejadoETotalDaMesmaVersao() {

        var linha = new DistributionPlanItem();
        linha.setQuantidade(23, ORDEM, PLANO_IRRESTRITO);
        linha.setQuantidade(11, PLANEJADO, PLANO_IRRESTRITO);
        linha.setQuantidade(17, ORDEM, PLANO_RESTRITO);
        linha.setQuantidade(7, PLANEJADO, PLANO_RESTRITO);

        // Uma versão sem movimento e um zero gravado não herdam as ordens do irrestrito.
        assertEquals(0, linha.getQuantidade(ORDEM, PLANO_TRABALHO));
        linha.setQuantidade(0, ORDEM, PLANO_TRABALHO);
        linha.setQuantidade(4, PLANEJADO, PLANO_TRABALHO);
        assertEquals(4, linha.getQuantidade(TOTAL, PLANO_TRABALHO));
        linha.setQuantidade(3, ORDEM, PLANO_TRABALHO);
        assertEquals(3, linha.getQuantidade(ORDEM, PLANO_TRABALHO));
        assertEquals(4, linha.getQuantidade(PLANEJADO, PLANO_TRABALHO));
        assertEquals(7, linha.getQuantidade(TOTAL, PLANO_TRABALHO));
        assertEquals(24, linha.getQuantidade(TOTAL, PLANO_RESTRITO));
        assertEquals(34, linha.getQuantidade(TOTAL, PLANO_IRRESTRITO));

    }

    @Test
    void producaoMantemAsQuantidadesDeTrabalhoIndependentes() {

        var linha = new ProductionPlanItem();
        linha.setQuantidadeOrdemFirmeProducaoIrrestrita(23.0);
        linha.setQuantidadeOrdemFirmeProducaoRestrita(17.0);
        linha.setQuantidadeOrdemFirmeProducaoTrabalho(3.0);
        linha.setQuantidadeOrdemPlanejadaProducaoTrabalho(4.0);
        assertEquals(3, linha.getQuantidade(PLANO_TRABALHO, ORDEM));
        assertEquals(4, linha.getQuantidade(PLANO_TRABALHO, PLANEJADO));
        assertEquals(7, linha.getQuantidade(PLANO_TRABALHO, TOTAL));
        assertEquals(17, linha.getQuantidade(PLANO_RESTRITO, ORDEM));
        assertEquals(23, linha.getQuantidade(PLANO_IRRESTRITO, ORDEM));

    }

    @Test
    void parcelaDaDemandaUsaMesmaConversaoDaQuantidadeDistribuida() {

        var material = mock(Material.class);
        var caixa = mock(UnitOfMeasure.class);
        var peca = mock(UnitOfMeasure.class);
        var conversoes = mock(UnidadeMedidaProjection.class);
        when(conversoes.getConversaoParaUnidadeDestino(material, caixa, peca)).thenReturn(12.0);
        var chave = new DistributionPlanItem.DistributionPlanItemKey();
        chave.setProduto(material);
        var linha = new DistributionPlanItem(chave);
        linha.setUnidadeMedida(caixa);
        linha.setQuantidade(5, ORDEM, PLANO_RESTRITO);
        linha.setParcelaParaAtendimentoDemandaDireta(2, ORDEM, PLANO_RESTRITO);
        assertEquals(60, linha.getQuantidadeNaUnidadeMedidaTarget(ORDEM, PLANO_RESTRITO, peca, conversoes));
        assertEquals(24, linha.getQuantidadeAtendimentoCarteiraNaUnidadeMedidaTarget(
                ORDEM, PLANO_RESTRITO, peca, conversoes));

    }

}
