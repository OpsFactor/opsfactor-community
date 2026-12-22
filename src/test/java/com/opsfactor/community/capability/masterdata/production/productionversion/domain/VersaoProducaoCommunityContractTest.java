package com.opsfactor.community.capability.masterdata.production.productionversion.domain;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** Contratos da entidade única de versão de produção. */
class VersaoProducaoCommunityContractTest {

    @Test
    void shouldRejectRoutingAndBillOfMaterialsWithDifferentOutputs() {

        Location location = new Location("LOC");
        Routing roteiro = criaRoteiro(location, new Material("MAT-ROUTING"));
        BillOfMaterials listaTecnica = criaListaTecnica(location, new Material("MAT-BOM"));

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> new ProductionVersion("PV", location, 1, roteiro, listaTecnica));

        Assertions.assertEquals(
                "Routing and BOM output materials differ",
                illegalStateException.getMessage());

    }

    @Test
    void shouldRejectMissingGenericMasterReferences() {

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> new ProductionVersion(
                        "PV",
                        new Location("LOC"),
                        1,
                        null,
                        null));

        Assertions.assertEquals(
                "Production version requires location, routing and BOM",
                illegalStateException.getMessage());

    }

    @Test
    void sentinelShouldFailExplicitlyWhenConsumedAsAProductiveVersion() {

        ProductionVersion sentinela = new ProductionVersion();
        sentinela.setId(ProductionVersion.ID_VERSAO_PRODUCAO_VAZIA);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                sentinela::getRoteiros);

        Assertions.assertEquals(
                "Production version sentinel does not expose productive master data",
                illegalStateException.getMessage());

    }

    private static Routing criaRoteiro(Location location, Material materialOutput) {

        Routing roteiro = new Routing();
        roteiro.setLocation(location);
        roteiro.setMaterialOutput(materialOutput);
        return roteiro;

    }

    private static BillOfMaterials criaListaTecnica(Location location, Material materialOutput) {

        BillOfMaterials listaTecnica = new BillOfMaterials();
        listaTecnica.setLocation(location);
        listaTecnica.setMaterialOutput(materialOutput);
        return listaTecnica;

    }

}
