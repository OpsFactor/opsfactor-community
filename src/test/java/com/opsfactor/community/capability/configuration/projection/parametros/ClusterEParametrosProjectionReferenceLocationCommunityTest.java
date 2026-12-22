package com.opsfactor.community.capability.configuration.projection.parametros;

import com.opsfactor.community.capability.configuration.domain.MaterialLocationParameters;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.platform.utility.Constantes;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Garante que o snapshot de parametros resolve a location de referencia uma
 * unica vez, antes dos calculos em lote.
 */
class CadastroEParametrosProjectionReferenceLocationCommunityTest {

    @Test
    void projectionShouldReadParametersFromTheDirectReferenceOnly() {

        Material material = new Material("MAT-01");
        Location requestedLocation = new Location("LOC-REQUESTED");
        Location referenceLocation = new Location("LOC-REFERENCE");
        Location chainedReferenceLocation = new Location("LOC-CHAINED");
        requestedLocation.setReferenceLocationForProductLocationParameters(referenceLocation);
        referenceLocation.setReferenceLocationForProductLocationParameters(chainedReferenceLocation);

        MaterialLocationParameters referenceParameters = getParameters(
                material,
                referenceLocation,
                Constantes.StatusProduto.NOVO);
        MaterialLocationParameters chainedReferenceParameters = getParameters(
                material,
                chainedReferenceLocation,
                Constantes.StatusProduto.DESCONTINUADO);

        CadastroEParametrosProjection cadastroEParametrosProjection =
                new CadastroEParametrosProjection();
        cadastroEParametrosProjection.locationMap = Map.of(
                requestedLocation.getId(), requestedLocation,
                referenceLocation.getId(), referenceLocation,
                chainedReferenceLocation.getId(), chainedReferenceLocation);
        cadastroEParametrosProjection.locationForProductLocationParametersMap = Map.of(
                requestedLocation, referenceLocation,
                referenceLocation, chainedReferenceLocation,
                chainedReferenceLocation, chainedReferenceLocation);
        cadastroEParametrosProjection.mapaParametrosProdutoLocation = Map.of(
                referenceLocation, Map.of(material, referenceParameters),
                chainedReferenceLocation, Map.of(material, chainedReferenceParameters));

        Assertions.assertEquals(
                Constantes.StatusProduto.NOVO,
                cadastroEParametrosProjection.getStatusProduto(
                        material,
                        requestedLocation,
                        LocalDateTime.of(2026, 1, 1, 0, 0)),
                "O snapshot deve usar o destino pre-resolvido do unico salto.");

    }

    private MaterialLocationParameters getParameters(
            Material material,
            Location location,
            Constantes.StatusProduto statusProduto) {

        MaterialLocationParameters parametrosProdutoLocation =
                new MaterialLocationParameters(
                        new MaterialLocationParameters.ParametrosProdutoLocationCompositeKey(
                                material,
                                location));
        parametrosProdutoLocation.setEstagioCicloVida(statusProduto);

        return parametrosProdutoLocation;

    }
}
