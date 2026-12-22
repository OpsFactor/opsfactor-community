package com.opsfactor.community.capability.configuration.domain;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.platform.utility.Constantes;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommunityNewProductStatusTest {

    @Test
    void produtoComDataIntroducaoNaoFicaNovoQuandoJanelaCommunityEZero() {

        GlobalParameters parametrosGlobais = new GlobalParameters();
        Material produto = new Material();
        produto.setDataIntroducao(LocalDateTime.of(2026, 1, 10, 0, 0));

        assertEquals(
                Constantes.StatusProduto.NAO_LANCADO,
                produto.getStatusProduto(LocalDateTime.of(2026, 1, 9, 23, 59), parametrosGlobais));
        assertEquals(
                Constantes.StatusProduto.REGULAR,
                produto.getStatusProduto(LocalDateTime.of(2026, 1, 10, 0, 0), parametrosGlobais));

    }

    @Test
    void locationComDataIntroducaoNaoFicaNovaQuandoJanelaCommunityEZero() {

        GlobalParameters parametrosGlobais = new GlobalParameters();
        Location location = new Location();
        location.setDataIntroducao(LocalDate.of(2026, 1, 10));

        assertEquals(
                Constantes.StatusProduto.NAO_LANCADO,
                location.getStatusLocation(LocalDate.of(2026, 1, 9), parametrosGlobais));
        assertEquals(
                Constantes.StatusProduto.REGULAR,
                location.getStatusLocation(LocalDate.of(2026, 1, 10), parametrosGlobais));

    }

    @Test
    void parametroMaterialLocationNaoCriaJanelaDeProdutoNovoNoCommunity() {

        GlobalParameters parametrosGlobais = new GlobalParameters();
        Material produto = new Material();
        produto.setId("MAT-1");
        Location location = new Location("LOC-1");
        MaterialLocationParameters parametrosProdutoLocation = new MaterialLocationParameters(
                new MaterialLocationParameters.ParametrosProdutoLocationCompositeKey(produto, location));
        parametrosProdutoLocation.setDataIntroducao(LocalDateTime.of(2026, 1, 10, 0, 0));

        assertEquals(
                Constantes.StatusProduto.NAO_LANCADO,
                parametrosProdutoLocation.getStatusProduto(LocalDateTime.of(2026, 1, 9, 23, 59), parametrosGlobais));
        assertEquals(
                Constantes.StatusProduto.REGULAR,
                parametrosProdutoLocation.getStatusProduto(LocalDateTime.of(2026, 1, 10, 0, 0), parametrosGlobais));

    }

}
