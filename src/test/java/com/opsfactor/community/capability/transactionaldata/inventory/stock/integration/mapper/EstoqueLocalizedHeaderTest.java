package com.opsfactor.community.capability.transactionaldata.inventory.stock.integration.mapper;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class EstoqueLocalizedHeaderTest {

    @Test
    void localizesTheHeaderWithoutChangingItsShapeOrEnglishContract() {

        var mapper = new EstoqueIntegrationMapper();
        var portuguese = mapper.getFileHeaderRows(null, Locale.forLanguageTag("pt-BR"))
                .getFirst().getRowAsStringListWithEmptyFieldsAsNull();
        var english = mapper.getFileHeaderRows(null, Locale.ENGLISH)
                .getFirst().getRowAsStringListWithEmptyFieldsAsNull();
        assertThat(portuguese).containsExactly("Código da localidade", "Código do material",
                "Data de referência (estoque no início da data de referência)",
                "Código da unidade de medida", "Quantidade");
        assertThat(english).isEqualTo(mapper.getProcessedFileHeaders(Locale.ENGLISH));
        assertThat(portuguese).hasSameSizeAs(english);

    }
}
