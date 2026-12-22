package com.opsfactor.community.capability.masterdata.network.supplynetwork.repository;

import java.lang.reflect.Method;
import java.util.List;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

/**
 * Contrato das fotografias administrativas de transportation lanes Community.
 */
class LinhaTransporteRepositoryQueryContractTest {

    @Test
    void transportationLaneListSnapshotShouldFetchEveryRelationReadByTheMapper()
            throws Exception {

        Method method = LinhaTransporteRepository.class.getDeclaredMethod(
                "customFindForFrontByVersaoMalha",
                SupplyNetworkVersion.class);

        Assertions.assertEquals(List.class, method.getReturnType());

        String query = method.getAnnotation(Query.class).value();
        Assertions.assertTrue(query.contains("SELECT DISTINCT lt FROM TransportationLane lt"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.linhaTransporteCompositeKey.versaoMalha vm"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.linhaTransporteCompositeKey.locationOrigem lo"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.linhaTransporteCompositeKey.locationDestino ld"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.unidadeMedidaLoteMinimoMultiploTransporte uom"));

    }

    @Test
    void transportationLaneMaterialListSnapshotShouldFetchEveryRelationReadByTheMapper()
            throws Exception {

        Method method = LinhaTransporteProdutoRepository.class.getDeclaredMethod(
                "customFindForFrontByVersaoMalha",
                SupplyNetworkVersion.class);

        Assertions.assertEquals(List.class, method.getReturnType());

        String query = method.getAnnotation(Query.class).value();
        Assertions.assertTrue(query.contains("SELECT DISTINCT ltp FROM TransportationLaneMaterial ltp"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH ltp.linhaTransporteProdutoCompositeKey.produto p"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH ltp.linhaTransporteProdutoCompositeKey.linhaTransporte lt"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.linhaTransporteCompositeKey.versaoMalha vm"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.linhaTransporteCompositeKey.locationOrigem lo"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.linhaTransporteCompositeKey.locationDestino ld"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH lt.unidadeMedidaLoteMinimoMultiploTransporte laneUom"));
        Assertions.assertTrue(query.contains("LEFT JOIN FETCH ltp.unidadeMedidaLoteMinimoMultiploTransporte overrideUom"));

    }

}
