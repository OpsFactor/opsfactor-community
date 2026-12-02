package com.opsfactor.community.web.configuration.dataformat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.accept.ContentNegotiationManager;
import org.springframework.web.accept.HeaderContentNegotiationStrategy;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Valida a seleção real do conversor e os cabeçalhos de relatórios de grade. */
class GridReportLocaleHttpTest {

    @Test
    void gridHeadersFollowUserLocaleOnlyForRequestedTabularFormats() throws Exception {

        ObjectMapper mapper = new ObjectMapper();
        AtomicInteger localeRequests = new AtomicInteger();
        DataFormatPolicy policy = new DataFormatPolicy(java.util.EnumSet.allOf(DataFormat.class));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new GridController())
                .setContentNegotiationManager(new ContentNegotiationManager(new DataFormatNegotiationStrategy(policy), new HeaderContentNegotiationStrategy()))
                .setMessageConverters(new DataFormatHttpMessageConverter(mapper, ",", policy, request -> {
                    localeRequests.incrementAndGet();
                    return Locale.forLanguageTag("pt-BR");
                }), new MappingJackson2HttpMessageConverter(mapper))
                .build();

        String csv = mvc.perform(get("/api/secured/planning/demand/changelog/1").param("format", "csv"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(csv.contains("ID do plano de demanda"));
        assertTrue(csv.contains("Cliente personalizado"));
        assertTrue(csv.contains("0001"));

        byte[] xlsx = mvc.perform(get("/api/secured/planning/demand/changelog/1").param("format", "xlsx"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertEquals("ID do plano de demanda", workbook.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals("0001", workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
        }

        String canonical = mvc.perform(get("/api/secured/planning/demand/changelog/1").param("format", "csv").param("localizedHeaders", "false"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(canonical.contains("Demand Plan Id"));
        mvc.perform(get("/api/secured/planning/demand/changelog/1").param("format", "arrow"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/secured/planning/demand/changelog/1"))
                .andExpect(status().isOk());
        assertEquals(2, localeRequests.get());

    }

    @Test
    void deploymentGroupsRetainDistinctHeadersAndValues() throws Exception {

        GridColumn base = new GridColumn(null, "Inventory in Base UOM");
        base.children = List.of(new GridColumn("baseOnHandInventoryOrigin", "On-Hand Inventory at Origin"));
        GridColumn transfer = new GridColumn(null, "Inventory in Transfer UOM");
        transfer.children = List.of(new GridColumn("transferOnHandInventoryOrigin", "On-Hand Inventory at Origin"));
        AgGridDTO grid = new AgGridDTO();
        grid.columnDefs = List.of(base, transfer);
        grid.data = List.of(Map.of("baseOnHandInventoryOrigin", 12, "transferOnHandInventoryOrigin", 4));

        List<List<Object>> localized = DataFormatGridAdapter.matrix(grid, new ObjectMapper(), false, Locale.forLanguageTag("pt-BR"));
        assertEquals(List.of("Estoque na unidade de base / Estoque disponível na origem",
                "Estoque na unidade de transferência / Estoque disponível na origem"), localized.get(0));
        assertEquals(List.of(12, 4), localized.get(1));
        assertEquals("Inventory in Base UOM / On-Hand Inventory at Origin",
                DataFormatGridAdapter.matrix(grid, new ObjectMapper()).get(0).get(0));

    }

    @Test
    void fixedReportLabelsUseFieldIdentityAndKeepCustomerLabels() throws Exception {

        AgGridDTO grid = new AgGridDTO();
        grid.columnDefs = List.of(
                new GridColumn("prioritaryOriginId", "Prioritary Origin Id"),
                new GridColumn("documentId", "Document Id"),
                new GridColumn("quantity", "Quantity (in sellout document UOM)"),
                new GridColumn("custom", "Document Id"),
                new GridColumn("customMaterial", "Material Id"));
        grid.data = List.of(Map.of("prioritaryOriginId", "A", "documentId", "D", "quantity", 3, "custom", "X", "customMaterial", "Y"));

        List<List<Object>> portuguese = DataFormatGridAdapter.matrix(grid, new ObjectMapper(), false, Locale.forLanguageTag("pt-BR"));
        assertEquals(List.of("ID da origem prioritária", "ID do documento", "Quantidade na unidade do documento de sell-out", "Document Id", "Material Id"), portuguese.get(0));
        assertEquals(List.of("A", "D", 3, "X", "Y"), portuguese.get(1));
        assertEquals(List.of("Prioritary Origin Id", "Document Id", "Quantity (in sellout document UOM)", "Document Id (custom)", "Material Id"),
                DataFormatGridAdapter.matrix(grid, new ObjectMapper()).get(0));

    }

    public static class AgGridDTO {
        public List<GridColumn> columnDefs = List.of(new GridColumn("demandPlanId", "Demand Plan Id"), new GridColumn("custom", "Cliente personalizado"));
        public List<Map<String, Object>> data = List.of(Map.of("demandPlanId", "0001", "custom", "A"));
    }

    public static class GridColumn {
        public String field;
        public String headerName;
        public List<GridColumn> children;
        GridColumn(String field, String headerName) { this.field = field; this.headerName = headerName; }
    }

    @RestController
    public static class GridController {
        @GetMapping("/api/secured/planning/demand/changelog/1")
        public ResponseEntity<AgGridDTO> get() { return ResponseEntity.ok(new AgGridDTO()); }
    }
}
