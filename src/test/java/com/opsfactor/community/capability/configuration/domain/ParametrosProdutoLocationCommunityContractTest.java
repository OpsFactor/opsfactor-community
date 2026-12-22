package com.opsfactor.community.capability.configuration.domain;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;

/**
 * Contratos Community dos parametros material/location usados por planejamento.
 */
class ParametrosProdutoLocationCommunityContractTest {

    @Test
    void productionMinimumLotShouldTreatNullAsOperationalAbsence() {

        MaterialLocationParameters parametrosProdutoLocation =
                criaParametrosProdutoLocation();

        Assertions.assertTrue(parametrosProdutoLocation.getLoteMinimoProducao().isEmpty());

    }

    @Test
    void productionMultipleShouldReturnPositiveValueWhenRegistered() {

        MaterialLocationParameters parametrosProdutoLocation =
                criaParametrosProdutoLocation();
        parametrosProdutoLocation.setMultiploProducao(8.0d);

        OptionalDouble optionalMultiploProducao =
                parametrosProdutoLocation.getMultiploProducao();

        Assertions.assertTrue(optionalMultiploProducao.isPresent());
        Assertions.assertEquals(
                8.0d,
                optionalMultiploProducao.getAsDouble());

    }

    @Test
    void frozenDemandPlanningHorizonShouldTreatNullAsZeroDays() {

        MaterialLocationParameters parametrosProdutoLocation =
                criaParametrosProdutoLocation();

        Assertions.assertEquals(
                0,
                parametrosProdutoLocation.getNumeroDiasHorizonteCongeladoDp());

    }

    @Test
    void frozenDemandPlanningHorizonShouldRejectNegativeValue() {

        MaterialLocationParameters parametrosProdutoLocation =
                criaParametrosProdutoLocation();
        parametrosProdutoLocation.setNumeroDiasHorizonteCongeladoDp(-1);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                parametrosProdutoLocation::getNumeroDiasHorizonteCongeladoDp);

        Assertions.assertEquals(
                "Frozen Demand Planning horizon must be non-negative for material MAT / location PLANT: -1.",
                illegalStateException.getMessage());

    }

    private static MaterialLocationParameters criaParametrosProdutoLocation() {

        return new MaterialLocationParameters(
                new MaterialLocationParameters.ParametrosProdutoLocationCompositeKey(
                        new Material("MAT"),
                        new Location("PLANT")));

    }
}
