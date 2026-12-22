package com.opsfactor.community.capability.masterdata.production.productionversion.service;

import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.production.productionversion.repository.VersaoProducaoRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

/** Contratos da sentinela mantida na entidade única de versão de produção. */
class VersaoProducaoServiceCommunityContractTest {

    @Test
    void shouldReturnThePersistedCanonicalSentinel() {

        VersaoProducaoRepository versaoProducaoRepository = Mockito.mock(VersaoProducaoRepository.class);
        ProductionVersion sentinelaPersistida = criaSentinela();
        Mockito.when(versaoProducaoRepository.findById(ProductionVersion.ID_VERSAO_PRODUCAO_VAZIA))
                .thenReturn(Optional.of(sentinelaPersistida));
        VersaoProducaoService versaoProducaoService = criaService(versaoProducaoRepository);

        ProductionVersion resultado = versaoProducaoService.getOuPersisteVersaoProducaoInexistente();

        Assertions.assertSame(sentinelaPersistida, resultado);
        Mockito.verify(versaoProducaoRepository, Mockito.never()).save(Mockito.any());

    }

    @Test
    void shouldCreateTheCanonicalSentinelUsingTheGenericRepository() {

        VersaoProducaoRepository versaoProducaoRepository = Mockito.mock(VersaoProducaoRepository.class);
        Mockito.when(versaoProducaoRepository.findById(ProductionVersion.ID_VERSAO_PRODUCAO_VAZIA))
                .thenReturn(Optional.empty());
        Mockito.when(versaoProducaoRepository.save(Mockito.any(ProductionVersion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        VersaoProducaoService versaoProducaoService = criaService(versaoProducaoRepository);

        ProductionVersion resultado = versaoProducaoService.getOuPersisteVersaoProducaoInexistente();

        ArgumentCaptor<ProductionVersion> captor = ArgumentCaptor.forClass(ProductionVersion.class);
        Mockito.verify(versaoProducaoRepository).save(captor.capture());
        Assertions.assertSame(captor.getValue(), resultado);
        Assertions.assertTrue(resultado.isVersaoProducaoInexistente());
        Assertions.assertFalse(resultado.getAtivo());

    }

    private static ProductionVersion criaSentinela() {

        ProductionVersion versaoProducao = new ProductionVersion();
        versaoProducao.setId(ProductionVersion.ID_VERSAO_PRODUCAO_VAZIA);
        versaoProducao.setAtivo(false);
        return versaoProducao;

    }

    private static VersaoProducaoService criaService(
            VersaoProducaoRepository versaoProducaoRepository) {

        VersaoProducaoService versaoProducaoService = new VersaoProducaoService();
        ReflectionTestUtils.setField(
                versaoProducaoService,
                "versaoProducaoRepository",
                versaoProducaoRepository);
        return versaoProducaoService;

    }

}
