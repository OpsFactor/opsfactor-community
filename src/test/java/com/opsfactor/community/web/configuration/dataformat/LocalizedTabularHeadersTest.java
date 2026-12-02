package com.opsfactor.community.web.configuration.dataformat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LocalizedTabularHeadersTest {

    static class Row {
        public String code = "SKU";
        public int quantity = 12;
    }

    @Test
    void translatesDisplayedDtoHeadersWithoutChangingFieldLookupOrJson() throws Exception {

        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        DataFormatCodec codec = new DataFormatCodec(mapper);
        var type = mapper.getTypeFactory().constructCollectionType(List.class, Row.class);
        var values = List.of(new Row());
        var canonical = List.of("code", "quantity");
        var translated = List.of("Código", "Quantidade");
        var csv = new ByteArrayOutputStream();
        codec.prepareWrite(values, type, DataFormat.CSV, Map.of(), canonical, translated).writeTo(csv);
        assertEquals("Código,Quantidade\nSKU,12\n", csv.toString(StandardCharsets.UTF_8));
        var noHeaders = new ByteArrayOutputStream();
        codec.prepareWrite(values, type, DataFormat.CSV, Map.of("csvIncludeHeaders", "false"),
                canonical, translated).writeTo(noHeaders);
        assertEquals("SKU,12\n", noHeaders.toString(StandardCharsets.UTF_8));

        var xlsx = new ByteArrayOutputStream();
        codec.prepareWrite(values, type, DataFormat.XLSX, Map.of(), canonical, translated).writeTo(xlsx);
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(xlsx.toByteArray()))) {
            assertEquals("Código", workbook.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals("SKU", workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
        }
        var json = new ByteArrayOutputStream();
        codec.prepareWrite(values, type, DataFormat.JSON, Map.of(), canonical, translated).writeTo(json);
        assertEquals("[{\"code\":\"SKU\",\"quantity\":12}]", json.toString(StandardCharsets.UTF_8));

    }

    @Test
    void translatesMatrixHeaderAndRejectsChangedOrAmbiguousLayouts() throws Exception {

        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        DataFormatCodec codec = new DataFormatCodec(mapper);
        var type = mapper.getTypeFactory().constructCollectionType(List.class,
                mapper.getTypeFactory().constructCollectionType(List.class, Object.class));
        List<List<Object>> matrix = List.of(List.of("code", "quantity"), List.of("SKU", 12));
        var csv = new ByteArrayOutputStream();
        codec.prepareWrite(matrix, type, DataFormat.CSV, Map.of(), List.of("code", "quantity"),
                List.of("Código", "Quantidade")).writeTo(csv);
        assertEquals("Código,Quantidade\nSKU,12\n", csv.toString(StandardCharsets.UTF_8));
        assertEquals(List.of("code", "quantity"), matrix.getFirst());
        assertThrows(IOException.class, () -> codec.prepareWrite(matrix, type, DataFormat.CSV, Map.of(),
                List.of("quantity", "code"), List.of("Quantidade", "Código")));
        assertThrows(IOException.class, () -> codec.prepareWrite(matrix, type, DataFormat.CSV, Map.of(),
                List.of("code", "quantity"), List.of("Código", "Código")));

    }
}
