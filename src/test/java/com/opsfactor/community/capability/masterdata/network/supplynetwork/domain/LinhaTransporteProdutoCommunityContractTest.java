package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;

/**
 * Contratos Community dos overrides fisicos de transporte por material.
 */
class LinhaTransporteProdutoCommunityContractTest {

    @Test
    void minimumLotShouldInheritTransportationLineWhenMaterialOverrideIsNull() {

        TransportationLane linhaTransporte =
                criaLinhaTransporte();
        linhaTransporte.setLoteMinimoTransporte(20.0d);
        TransportationLaneMaterial linhaTransporteProduto =
                criaLinhaTransporteProduto(linhaTransporte);

        Assertions.assertEquals(
                20.0d,
                linhaTransporteProduto.getLoteMinimoTransporte());

    }

    @Test
    void leadTimeOverrideShouldRejectNegativeValueInsteadOfMaskingAsZero() {

        TransportationLaneMaterial linhaTransporteProduto =
                criaLinhaTransporteProduto(criaLinhaTransporte());
        linhaTransporteProduto.setLeadTimeDias(-1);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                linhaTransporteProduto::getLeadTimeDias);

        Assertions.assertEquals(
                "Transportation line material lead time days must be non-negative for ORIGIN -> DEST / material MAT: -1.",
                illegalStateException.getMessage());

    }

    @Test
    void multipleShouldInheritTransportationLineWhenMaterialOverrideIsNull() {

        TransportationLane linhaTransporte =
                criaLinhaTransporte();
        linhaTransporte.setMultiploTransporte(5.0d);
        TransportationLaneMaterial linhaTransporteProduto =
                criaLinhaTransporteProduto(linhaTransporte);

        OptionalDouble optionalMultiploTransporte =
                linhaTransporteProduto.getMultiploTransporte();

        Assertions.assertTrue(optionalMultiploTransporte.isPresent());
        Assertions.assertEquals(
                5.0d,
                optionalMultiploTransporte.getAsDouble());

    }

    private static TransportationLane criaLinhaTransporte() {

        return new TransportationLane(
                new TransportationLane.LinhaTransporteCompositeKey(
                        new SupplyNetworkVersion("NETWORK"),
                        new Location("ORIGIN"),
                        new Location("DEST")));

    }

    private static TransportationLaneMaterial criaLinhaTransporteProduto(
            TransportationLane linhaTransporte) {

        return new TransportationLaneMaterial(
                new TransportationLaneMaterial.LinhaTransporteProdutoCompositeKey(
                        linhaTransporte,
                        new Material("MAT")));

    }
}
