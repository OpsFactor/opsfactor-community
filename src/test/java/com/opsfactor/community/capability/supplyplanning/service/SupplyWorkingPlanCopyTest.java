package com.opsfactor.community.capability.supplyplanning.service;

import com.opsfactor.community.capability.supplyplanning.distributionplan.repository.DistributionPlanItemRepository;
import com.opsfactor.community.capability.supplyplanning.productionplan.repository.ProductionPlanLinhaRepository;
import com.opsfactor.community.capability.supplyplanning.service.spi.SupplyPlanFirmProductionOrdersSpi;
import com.opsfactor.community.capability.supplyplanning.service.spi.SupplyPlanOpenOrdersHeuristicSpi;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;
import org.springframework.test.util.ReflectionTestUtils;

import static com.opsfactor.community.platform.utility.Constantes.TipoPlano.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** A seleção do plano e a disponibilidade da carteira são decisões independentes. */
class SupplyWorkingPlanCopyTest {

    private final SupplyPlanService servico = new SupplyPlanService();
    private final DistributionPlanItemRepository distribuicao = mock(DistributionPlanItemRepository.class);
    private final ProductionPlanLinhaRepository producao = mock(ProductionPlanLinhaRepository.class);

    SupplyWorkingPlanCopyTest() {

        ReflectionTestUtils.setField(servico, "distributionPlanItemRepository", distribuicao);
        ReflectionTestUtils.setField(servico, "productionPlanLinhaRepository", producao);

    }

    @Test
    void semExtensoesNeutralizaSomenteAsOrdensFirmes() {

        servico.sincronizaOrdensFirmesTrabalho(42L, PLANO_RESTRITO);
        verify(distribuicao).neutralizaOrdensFirmesPlanoTrabalho(42L);
        verify(producao).neutralizaOrdensFirmesPlanoTrabalho(42L);
        verifyNoMoreInteractions(distribuicao, producao);

    }

    @Test
    void cadaExtensaoHabilitaACopiaDaPropriaFamilia() {

        ReflectionTestUtils.setField(servico, "supplyPlanOpenOrdersHeuristicSpi", mock(SupplyPlanOpenOrdersHeuristicSpi.class));
        servico.sincronizaOrdensFirmesTrabalho(42L, PLANO_IRRESTRITO);
        verify(distribuicao).atualizaOrdensFirmesPlanoTrabalhoComPlanoIrrestrito(42L);
        verify(producao).neutralizaOrdensFirmesPlanoTrabalho(42L);

        ReflectionTestUtils.setField(servico, "supplyPlanFirmProductionOrdersSpi", mock(SupplyPlanFirmProductionOrdersSpi.class));
        servico.sincronizaOrdensFirmesTrabalho(43L, PLANO_RESTRITO);
        verify(distribuicao).atualizaOrdensFirmesPlanoTrabalhoComPlanoRestrito(43L);
        verify(producao).atualizaOrdensFirmesPlanoTrabalhoComPlanoRestrito(43L);
        verifyNoMoreInteractions(distribuicao, producao);

    }

    @Test
    void sincronizacaoNaoAceitaOProprioPlanoDeTrabalhoComoOrigem() {

        assertThrows(IllegalArgumentException.class, () -> servico.sincronizaOrdensFirmesTrabalho(42L, PLANO_TRABALHO));
        verifyNoInteractions(distribuicao, producao);

    }

    @Test
    void updatesEmLoteCopiamAVersaoSelecionadaNoPlanoInformado() throws Exception {

        for (String origem : new String[]{"Restrito", "Irrestrito"}) {
            String metodo = "atualizaOrdensFirmesPlanoTrabalhoComPlano" + origem;
            String sufixo = origem.substring(0, origem.length() - 1) + "a";
            String transferencia = DistributionPlanItemRepository.class.getMethod(metodo, Long.class)
                    .getAnnotation(Query.class).value();
            assertTrue(transferencia.contains("quantidadeOrdemFirmeTrabalho = COALESCE(dpl.quantidadeOrdemFirme" + sufixo));
            assertTrue(transferencia.contains("WHERE dpl.key.supplyPlan.id = :supplyPlanId"));
            String fabricacao = ProductionPlanLinhaRepository.class.getMethod(metodo, Long.class)
                    .getAnnotation(Query.class).value();
            assertTrue(fabricacao.contains("quantidadeOrdemFirmeProducaoTrabalho = COALESCE(ppl.quantidadeOrdemFirmeProducao" + sufixo));
            assertTrue(fabricacao.contains("WHERE ppl.productionPlanLinhaCompositeKey.supplyPlan.id = :supplyPlanId"));
        }

    }

}
