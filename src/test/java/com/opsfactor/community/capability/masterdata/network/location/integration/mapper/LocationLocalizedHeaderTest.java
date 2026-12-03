package com.opsfactor.community.capability.masterdata.network.location.integration.mapper;

import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.CaracteristicaLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LocationLocalizedHeaderTest {

    @Test
    void localizedHeadersKeepTheCommunityLayoutAndDynamicColumns() {

        LocationIntegrationMapper mapper = new LocationIntegrationMapper();
        CaracteristicaLocation characteristic = new CaracteristicaLocation();
        characteristic.setDescricao("Região cadastrada");
        LocationIntegrationSupportData support = LocationIntegrationSupportData.builder()
                .caracteristicaLocationList(List.of(characteristic)).build();
        List<String> english = mapper.getFileHeaderRows(support, Locale.ENGLISH).getFirst()
                .getRowAsStringListWithEmptyFieldsAsNull();
        List<String> portuguese = mapper.getFileHeaderRows(support, Locale.forLanguageTag("pt-BR")).getFirst()
                .getRowAsStringListWithEmptyFieldsAsNull();

        assertEquals(14, english.size());
        assertEquals(english.size(), portuguese.size());
        assertEquals("Código da localidade", portuguese.getFirst());
        assertEquals("Região cadastrada", portuguese.getLast());

    }
}
