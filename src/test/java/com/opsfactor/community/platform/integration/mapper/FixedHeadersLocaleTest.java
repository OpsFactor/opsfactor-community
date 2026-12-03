package com.opsfactor.community.platform.integration.mapper;

import com.opsfactor.community.capability.masterdata.classification.characteristic.integration.LocationCharacteristicIntegrationMapper;
import com.opsfactor.community.capability.configuration.integration.mapper.ParametrosMaterialLocationIntegrationMapper;
import com.opsfactor.community.capability.masterdata.classification.characteristic.integration.LocationCharacteristicValueIntegrationMapper;
import com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicIntegrationMapper;
import com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationMapper;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.mapper.ConversaoUnidadeIntegrationMapper;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.mapper.ConversaoUnidadeProdutoIntegrationMapper;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.integration.mapper.PoliticaEstoquesIntegrationMapper;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.integration.mapper.PoliticaEstoquesMaterialLocationIntegrationMapper;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.mapper.LinhaTransporteProdutoIntegrationMapper;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.mapper.LinhaTransporteIntegrationMapper;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.mapper.VersaoMalhaIntegrationMapper;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.integration.mapper.ListaTecnicaComponenteIntegrationMapper;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.integration.mapper.ListaTecnicaIntegrationMapper;
import com.opsfactor.community.capability.masterdata.production.productionversion.integration.mapper.VersaoProducaoIntegrationMapper;
import com.opsfactor.community.capability.masterdata.production.productionresource.integration.mapper.RecursoProdutivoIntegrationMapper;
import com.opsfactor.community.capability.masterdata.production.productionresource.integration.mapper.DisponibilidadeRecursoProdutivoIntegrationMapper;
import com.opsfactor.community.capability.masterdata.production.routing.integration.mapper.RoteiroIntegrationMapper;
import com.opsfactor.community.capability.supplyplanning.distributionplan.integration.DistributionPlanIntegrationMapper;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.integration.mapper.InventoryPlanIntegrationMapper;
import com.opsfactor.community.capability.supplyplanning.productionplan.integration.ProductionPlanOccupationIntegrationMapper;
import com.opsfactor.community.capability.supplyplanning.productionplan.integration.ProductionPlanVolumeIntegrationMapper;
import com.opsfactor.community.capability.transactionaldata.sales.sellout.integration.mapper.SelloutIntegrationMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class FixedHeadersLocaleTest {

    @Test
    void fixedLayoutsKeepColumnOrderAndCanonicalEnglishAcrossLanguages() {

        List<IntegrationMapperInterface<?, ?, ?, ?>> mappers = List.of(
                new ParametrosMaterialLocationIntegrationMapper(),
                new LocationCharacteristicIntegrationMapper(), new LocationCharacteristicValueIntegrationMapper(),
                new PoliticaEstoquesIntegrationMapper(), new PoliticaEstoquesMaterialLocationIntegrationMapper(),
                new MaterialCharacteristicIntegrationMapper(), new MaterialCharacteristicValueIntegrationMapper(),
                new ConversaoUnidadeIntegrationMapper(), new ConversaoUnidadeProdutoIntegrationMapper(),
                new LinhaTransporteProdutoIntegrationMapper(), new VersaoMalhaIntegrationMapper(),
                new LinhaTransporteIntegrationMapper(), new RecursoProdutivoIntegrationMapper(),
                new DisponibilidadeRecursoProdutivoIntegrationMapper(), new RoteiroIntegrationMapper(),
                new ListaTecnicaComponenteIntegrationMapper(), new ListaTecnicaIntegrationMapper(),
                new VersaoProducaoIntegrationMapper(), new DistributionPlanIntegrationMapper(),
                new InventoryPlanIntegrationMapper(), new ProductionPlanOccupationIntegrationMapper(),
                new ProductionPlanVolumeIntegrationMapper(), new SelloutIntegrationMapper());
        Locale portuguese = Locale.forLanguageTag("pt-BR");
        for (var mapper : mappers) {
            var canonical = mapper.getProcessedFileHeaders(Locale.ENGLISH);
            var localized = mapper.getProcessedFileHeaders(portuguese);
            assertThat(localized).as(mapper.getClass().getSimpleName()).hasSameSizeAs(canonical);
            assertThat(localized).as(mapper.getClass().getSimpleName()).isNotEqualTo(canonical);
            assertThat(mapper.getFileHeaderRows(null, Locale.ENGLISH).getFirst().getRowAsStringListWithEmptyFieldsAsNull())
                    .isEqualTo(canonical);
            assertThat(mapper.getFileHeaderRows(null, portuguese).getFirst().getRowAsStringListWithEmptyFieldsAsNull())
                    .isEqualTo(localized);
        }
        assertThat(new SelloutIntegrationMapper().getProcessedFileHeaders(portuguese))
                .containsExactly("Código do documento", "Data de referência", "Código da localidade de origem",
                        "Código do material", "Código da unidade de medida", "Quantidade");

    }
    @org.junit.jupiter.api.Test
    void distributionHeadersKeepNewShipmentColumnsInBothLocales() {
        var mapper = new DistributionPlanIntegrationMapper();
        var english = mapper.getProcessedFileHeaders(Locale.ENGLISH);
        var portuguese = mapper.getProcessedFileHeaders(Locale.forLanguageTag("pt-BR"));
        assertThat(english).hasSize(16);
        assertThat(portuguese).hasSize(16);
        assertThat(english.subList(10, 16)).containsExactly(
                "Order Balance Without Shipment", "Fulfilled Order Balance Without Shipment",
                "Unfulfilled Order Balance Without Shipment", "Shipment in Picking",
                "Fulfilled Shipment in Picking", "Unfulfilled Shipment in Picking");
        assertThat(portuguese.subList(10, 16)).containsExactly(
                "Saldo de ordem sem remessa", "Saldo sem remessa atendido", "Saldo sem remessa não atendido",
                "Remessa em separação", "Remessa em separação atendida", "Remessa em separação não atendida");
    }
}
