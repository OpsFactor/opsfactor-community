package com.opsfactor.community.capability.masterdata.product.material.integration.mapper;

import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristic;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProdutoLocalizedHeaderTest {

    @Test
    void productHeadersKeepColumnOrderAndCustomerDefinedCharacteristics() {

        ProdutoIntegrationMapper mapper = new ProdutoIntegrationMapper();
        MaterialCharacteristic characteristic = new MaterialCharacteristic();
        characteristic.setDescricao("Linha comercial");
        ProdutoIntegrationSupportData support = ProdutoIntegrationSupportData.builder()
                .caracteristicaProdutoList(List.of(characteristic)).build();

        List<String> english = mapper.getFileHeaderRows(support, Locale.ENGLISH).getFirst()
                .getRowAsStringListWithEmptyFieldsAsNull();
        List<String> portuguese = mapper.getFileHeaderRows(support, Locale.forLanguageTag("pt-BR")).getFirst()
                .getRowAsStringListWithEmptyFieldsAsNull();

        assertEquals(english.size(), portuguese.size());
        assertEquals("Id", english.get(0));
        assertEquals("Código", portuguese.get(0));
        assertEquals("Descrição", portuguese.get(1));
        assertEquals("Linha comercial", english.getLast());
        assertEquals("Linha comercial", portuguese.getLast());

    }
}
