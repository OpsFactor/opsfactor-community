package com.opsfactor.community.capability.masterdata.production.productionversion.integration.mapper;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Contrato de extração da prioridade da entidade única de versão de produção.
 */
class VersaoProducaoIntegrationMapperTest {

    @Test
    void mapperShouldExportBlankPriorityWhenNoneIsRegistered() {

        VersaoProducaoIntegrationMapper mapper =
                new VersaoProducaoIntegrationMapper();
        ProductionVersion versaoProducao = new ProductionVersion();
        versaoProducao.setId("PV");
        versaoProducao.setLocation(new Location("LOC", "Location"));
        Material outputMaterial = new Material("MAT");
        versaoProducao.setRoteiro(new Routing());
        versaoProducao.getRoteiro().setId("ROUTING");
        versaoProducao.getRoteiro().setMaterialOutput(outputMaterial);
        versaoProducao.setListaTecnica(new BillOfMaterials());
        versaoProducao.getListaTecnica().setId("BOM");
        versaoProducao.getListaTecnica().setMaterialOutput(outputMaterial);

        /*
         * O fallback máximo continua disponível para heurísticas, porém o
         * contrato de data upload representa ausência de cadastro como nulo.
         */
        Assertions.assertEquals(Integer.MAX_VALUE, versaoProducao.getPrioridade());
        Assertions.assertNull(mapper.getDtoWithoutPrimaryKeyFromEntity(versaoProducao).priority);
        Assertions.assertNull(
                mapper.convertEntityToProcessedFileRow(versaoProducao, null)
                        .getColumnValueAsInteger(2));

    }

}
