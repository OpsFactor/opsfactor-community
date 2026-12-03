package com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class SupplyPlanImportWorkbookLocaleTest {

    @Test
    void localizedModelsCoverPhysicalAndFreightColumns() {

        var columns = List.of("locationId", "originId", "destinationId", "materialId", "productionVersionId",
                "date", "shippingDate", "receiptDate", "unitId", "firmConstrained", "firmUnconstrained",
                "plannedConstrained", "plannedUnconstrained", "constrained", "unconstrained", "forecastConstrained",
                "forecastUnconstrained", "ordersConstrained", "ordersUnconstrained", "originalForecast", "originalOrders",
                "fleetId", "quantity", "nature", "vehicleTypeId", "trips");
        assertTrue(SupplyPlanImportWorkbook.template(List.of(new SupplyPlanImportWorkbook.Definition("Data", columns)),
                Locale.forLanguageTag("pt-BR")).length > 0);

    }

    @Test
    void localizedAndCanonicalHeadersAreReadWithStableInternalKeys() throws Exception {

        var definition = new SupplyPlanImportWorkbook.Definition("Inventory", List.of("locationId", "materialId", "date"));
        Locale portuguese = Locale.forLanguageTag("pt-BR");
        for (Locale written : List.of(portuguese, Locale.ENGLISH)) {
            byte[] template = SupplyPlanImportWorkbook.template(List.of(definition), written);
            try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(template));
                 var output = new ByteArrayOutputStream()) {
                var sheet = workbook.getSheet("Inventory");
                assertEquals(written.equals(portuguese) ? "Código da localidade" : "locationId",
                        sheet.getRow(0).getCell(0).getStringCellValue());
                var row = sheet.createRow(1);
                row.createCell(0).setCellValue("L1");
                row.createCell(1).setCellValue("M1");
                row.createCell(2).setCellValue("2026-01-01");
                workbook.write(output);
                var file = new MockMultipartFile("file", output.toByteArray());
                var result = SupplyPlanImportWorkbook.read(file, List.of(definition), portuguese);
                assertEquals("L1", result.get("Inventory").getFirst().id("locationId"));
                if (written.equals(portuguese)) {
                    assertThrows(IllegalArgumentException.class,
                            () -> SupplyPlanImportWorkbook.read(file, List.of(definition), Locale.ENGLISH));
                    sheet.getRow(0).getCell(0).setCellValue("Código do local");
                    output.reset();
                    workbook.write(output);
                    var previousTemplate = new MockMultipartFile("file", output.toByteArray());
                    var previousResult = SupplyPlanImportWorkbook.read(previousTemplate, List.of(definition), portuguese);
                    assertEquals("L1", previousResult.get("Inventory").getFirst().id("locationId"));
                }
            }
        }

    }
}
