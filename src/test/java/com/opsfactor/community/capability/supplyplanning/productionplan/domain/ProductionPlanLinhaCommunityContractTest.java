package com.opsfactor.community.capability.supplyplanning.productionplan.domain;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

/**
 * Contrato Community das linhas de plano de producao.
 *
 * <p>O Community mantem producao como parte do Supply Planning heuristico.
 * Quando uma linha de plano fica inconsistente com roteiro ou lista tecnica,
 * o erro precisa mostrar o identificador da dimensao divergente. Isso e
 * especialmente importante durante a migracao Community/Enterprise, pois o
 * diagnostico precisa separar claramente divergencias de location, material,
 * roteiro e BOM.</p>
 */
class ProductionPlanLinhaCommunityContractTest {

    @Test
    void shouldRejectProductionVersionWhenRoutingAndBillOfMaterialsOutputsDiffer() {

        Location location = new Location("PLANT");
        Material materialLinha = new Material("FG_LINE");
        Material materialRoteiro = new Material("FG_ROUTING");
        BillOfMaterials listaTecnica = criaListaTecnica("BOM", location, materialLinha);
        Routing roteiro = criaRoteiro("ROUTING", location, materialRoteiro);
        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> criaProductionPlanLinha(
                        location,
                        materialLinha,
                        roteiro,
                        listaTecnica));

        Assertions.assertEquals(
                "Routing and BOM output materials differ",
                illegalStateException.getMessage());

    }

    @Test
    void shouldRejectProductionVersionWhenBillOfMaterialsAndRoutingOutputsDiffer() {

        Location location = new Location("PLANT");
        Material materialLinha = new Material("FG_LINE");
        Material materialListaTecnica = new Material("FG_BOM");
        Routing roteiro = criaRoteiro("ROUTING", location, materialLinha);
        BillOfMaterials listaTecnica = criaListaTecnica("BOM", location, materialListaTecnica);
        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                () -> criaProductionPlanLinha(
                        location,
                        materialLinha,
                        roteiro,
                        listaTecnica));

        Assertions.assertEquals(
                "Routing and BOM output materials differ",
                illegalStateException.getMessage());

    }

    @Test
    void productionQuantitiesShouldRejectNegativeRegisteredValues() {

        Location location = new Location("PLANT");
        Material materialLinha = new Material("FG_LINE");
        BillOfMaterials listaTecnica = criaListaTecnica("BOM", location, materialLinha);
        Routing roteiro = criaRoteiro("ROUTING", location, materialLinha);
        ProductionPlanItem productionPlanLinha = criaProductionPlanLinha(
                location,
                materialLinha,
                roteiro,
                listaTecnica);
        productionPlanLinha.setQuantidadeOrdemPlanejadaProducaoIrrestrita(-1.0d);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                productionPlanLinha::getQuantidadeOrdemPlanejadaProducaoIrrestrita);

        Assertions.assertEquals(
                "Production plan quantity unrestricted planned production must be finite and non-negative for "
                        + "material FG_LINE / location PLANT / reference date 2026-01-01T00:00: -1.0.",
                illegalStateException.getMessage());

    }

    @Test
    void productionQuantitiesShouldRejectNonFiniteRegisteredValues() {

        Location location = new Location("PLANT");
        Material materialLinha = new Material("FG_LINE");
        BillOfMaterials listaTecnica = criaListaTecnica("BOM", location, materialLinha);
        Routing roteiro = criaRoteiro("ROUTING", location, materialLinha);
        ProductionPlanItem productionPlanLinha = criaProductionPlanLinha(
                location,
                materialLinha,
                roteiro,
                listaTecnica);
        productionPlanLinha.setQuantidadeOrdemFirmeProducaoTrabalho(Double.NaN);

        IllegalStateException illegalStateException = Assertions.assertThrows(
                IllegalStateException.class,
                productionPlanLinha::getQuantidadeOrdemFirmeProducaoTrabalho);

        Assertions.assertEquals(
                "Production plan quantity work firm production must be finite and non-negative for "
                        + "material FG_LINE / location PLANT / reference date 2026-01-01T00:00: NaN.",
                illegalStateException.getMessage());

    }

    private static ProductionPlanItem criaProductionPlanLinha(
            Location location,
            Material materialLinha,
            Routing roteiro,
            BillOfMaterials listaTecnica) {

        SupplyPlan supplyPlan = new SupplyPlan();
        ProductionVersion versaoProducao =
                new ProductionVersion("PV", location, 1, roteiro, listaTecnica);
        ProductionPlanItem.ProductionPlanLinhaCompositeKey productionPlanLinhaCompositeKey =
                new ProductionPlanItem.ProductionPlanLinhaCompositeKey(
                        supplyPlan,
                        location,
                        versaoProducao,
                        roteiro,
                        listaTecnica,
                        LocalDateTime.of(2026, 1, 1, 0, 0));

        return new ProductionPlanItem(productionPlanLinhaCompositeKey, materialLinha);

    }

    private static Routing criaRoteiro(String id, Location location, Material material) {

        Routing roteiro = new Routing();
        roteiro.setId(id);
        roteiro.setLocation(location);
        roteiro.setMaterialOutput(material);

        return roteiro;

    }

    private static BillOfMaterials criaListaTecnica(String id, Location location, Material material) {

        BillOfMaterials listaTecnica = new BillOfMaterials();
        listaTecnica.setId(id);
        listaTecnica.setLocation(location);
        listaTecnica.setMaterialOutput(material);

        return listaTecnica;

    }

}
