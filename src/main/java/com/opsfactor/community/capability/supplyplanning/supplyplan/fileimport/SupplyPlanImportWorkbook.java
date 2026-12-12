package com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** XLSX contract shared by physical plans and the Enterprise freight overlay. */
public final class SupplyPlanImportWorkbook {

    private static final long MAX_WORKBOOK_BYTES = 10L * 1024 * 1024;
    private static final int MAX_ROWS_PER_SHEET = 100_000;

    private SupplyPlanImportWorkbook() {
    }

    public record Definition(String name, List<String> columns) {
    }

    /** Creates the exact sheet names and column order that the reader accepts. */
    public static byte[] template(List<Definition> definitions) {

        return template(definitions, Locale.ENGLISH);

    }

    /** Mantém os identificadores internos e apresenta títulos no idioma solicitado. */
    public static byte[] template(List<Definition> definitions, Locale locale) {

        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            for (Definition definition : definitions) {
                var sheet = workbook.createSheet(definition.name());
                var header = sheet.createRow(0);
                for (int column = 0; column < definition.columns().size(); column++) {
                    String label = columnLabel(definition.columns().get(column), locale);
                    header.createCell(column).setCellValue(label);
                    sheet.setColumnWidth(column, Math.max(26, label.length() + 2) * 256);
                }
                sheet.createFreezePane(0, 1);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not create Supply Plan workbook template.", exception);
        }

    }

    /** Reads literal cells since results imported from an external plan are a materialized snapshot. */
    public static Map<String, List<ImportRow>> read(MultipartFile file, List<Definition> definitions) {

        return read(file, definitions, Locale.ENGLISH);

    }

    /** Aceita o modelo canônico e o modelo localizado do usuário, preservando chaves internas. */
    public static Map<String, List<ImportRow>> read(MultipartFile file, List<Definition> definitions, Locale locale) {

        if (file.isEmpty() || file.getSize() > MAX_WORKBOOK_BYTES) {
            throw new IllegalArgumentException("Supply Plan XLSX files must be non-empty and at most 10 MiB each.");
        }
        try (var stream = file.getInputStream(); var workbook = new XSSFWorkbook(stream)) {
            if (workbook.getNumberOfSheets() != definitions.size()) {
                throw new IllegalArgumentException("Expected exactly these sheets: "
                        + definitions.stream().map(Definition::name).toList() + ".");
            }
            var rowsBySheet = new LinkedHashMap<String, List<ImportRow>>();
            for (Definition definition : definitions) {
                rowsBySheet.put(definition.name(), readSheet(workbook, definition, locale));
            }
            if (rowsBySheet.values().stream().allMatch(List::isEmpty)) {
                throw new IllegalArgumentException("Supply Plan workbook must contain at least one data row.");
            }
            return rowsBySheet;
        } catch (IOException | org.apache.poi.ooxml.POIXMLException exception) {
            throw new IllegalArgumentException("Supply Plan XLSX workbook could not be read: "
                    + definitions.stream().map(Definition::name).toList() + ".", exception);
        }

    }

    private static List<ImportRow> readSheet(XSSFWorkbook workbook, Definition definition, Locale locale) {

        Sheet sheet = workbook.getSheet(definition.name());
        if (sheet == null) {
            throw new IllegalArgumentException("Missing sheet " + definition.name() + ".");
        }
        var formatter = new DataFormatter(Locale.ROOT);
        var header = sheet.getRow(0);
        if (header == null || header.getLastCellNum() != definition.columns().size()) {
            throw new IllegalArgumentException(definition.name() + " must use the supplied template columns.");
        }
        for (int column = 0; column < definition.columns().size(); column++) {
            String canonical = definition.columns().get(column);
            String actual = formatter.formatCellValue(header.getCell(column)).strip();
            String localized = columnLabel(canonical, locale);
            // Planilhas emitidas antes da revisão usam o cabeçalho anterior.
            boolean previousLocationLabel = "pt-BR".equals(locale.toLanguageTag())
                    && "locationId".equals(canonical) && "Código do local".equals(actual);
            if (!canonical.equals(actual) && !localized.equals(actual) && !previousLocationLabel) {
                throw new IllegalArgumentException(definition.name() + " column " + (column + 1)
                        + " must be " + localized
                        + (canonical.equals(localized) ? "" : " (or " + canonical + ")") + ".");
            }
        }
        if (sheet.getLastRowNum() > MAX_ROWS_PER_SHEET) {
            throw new IllegalArgumentException(definition.name() + " exceeds 100,000 rows.");
        }
        List<ImportRow> rows = new ArrayList<>();
        for (int rowNumber = 1; rowNumber <= sheet.getLastRowNum(); rowNumber++) {
            var row = sheet.getRow(rowNumber);
            if (row == null) {
                continue;
            }
            Map<String, Object> values = new LinkedHashMap<>();
            for (Cell cell : row) {
                CellType type = cell.getCellType();
                if (type == CellType.BLANK || type == CellType.STRING && cell.getStringCellValue().isBlank()) {
                    continue;
                }
                if (cell.getColumnIndex() >= definition.columns().size()) {
                    throw new IllegalArgumentException(definition.name() + " row " + (rowNumber + 1)
                            + " has data outside the template columns.");
                }
                String name = definition.columns().get(cell.getColumnIndex());
                Object value = switch (type) {
                    case STRING -> cell.getStringCellValue().strip();
                    case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                            ? cell.getLocalDateTimeCellValue() : cell.getNumericCellValue();
                    default -> throw new IllegalArgumentException(definition.name() + " row " + (rowNumber + 1)
                            + ", " + name + " must contain literal text, a number, or a date.");
                };
                values.put(name, value);
            }
            if (!values.isEmpty()) {
                rows.add(new ImportRow(definition.name(), rowNumber + 1, values));
            }
        }
        return rows;

    }

    /** Traduz somente cabeçalhos conhecidos; os nomes das abas continuam estáveis. */
    private static String columnLabel(String column, Locale locale) {

        if (!"pt-BR".equals(locale.toLanguageTag())) return column;
        return switch (column) {
            case "locationId" -> "Código da localidade";
            case "originId" -> "Código da origem";
            case "destinationId" -> "Código do destino";
            case "materialId" -> "Código do material";
            case "productionVersionId" -> "Código da versão de produção";
            case "date" -> "Data";
            case "shippingDate" -> "Data de expedição";
            case "receiptDate" -> "Data de recebimento";
            case "unitId" -> "Código da unidade de medida";
            case "firmConstrained" -> "Firme restrito";
            case "firmUnconstrained" -> "Firme irrestrito";
            case "plannedConstrained" -> "Planejado restrito";
            case "plannedUnconstrained" -> "Planejado irrestrito";
            case "constrained" -> "Restrito";
            case "unconstrained" -> "Irrestrito";
            case "forecastConstrained" -> "Previsão restrita";
            case "forecastUnconstrained" -> "Previsão irrestrita";
            case "ordersConstrained" -> "Pedidos restritos";
            case "ordersUnconstrained" -> "Pedidos irrestritos";
            case "originalForecast" -> "Previsão original";
            case "originalOrders" -> "Pedidos originais";
            case "fleetId" -> "Código da frota";
            case "quantity" -> "Quantidade";
            case "nature" -> "Natureza";
            case "vehicleTypeId" -> "Código do tipo de veículo";
            case "trips" -> "Viagens";
            default -> throw new IllegalArgumentException("Unknown Supply Plan column: " + column);
        };

    }

    /** Keeps workbook row provenance so validation errors identify the field to fix. */
    public record ImportRow(String sheet, int number, Map<String, Object> cells) {

        public String id(String column) {

            Object value = cells.get(column);
            if (value instanceof String text) {
                return text;
            }
            if (value instanceof Double numeric && Double.isFinite(numeric)) {
                return java.math.BigDecimal.valueOf(numeric).stripTrailingZeros().toPlainString();
            }
            throw error(column + " is required.");

        }

        public LocalDate date(String column) {

            Object value = cells.get(column);
            if (value instanceof LocalDateTime dateTime) {
                return dateTime.toLocalDate();
            }
            if (value instanceof String text) {
                try {
                    return LocalDate.parse(text);
                } catch (DateTimeParseException exception) {
                    throw error(column + " must be an Excel date or ISO date YYYY-MM-DD.");
                }
            }
            throw error(column + " must be an Excel date or ISO date YYYY-MM-DD.");

        }

        public double quantity(String column) {

            Double quantity = optionalQuantity(column);
            if (quantity == null) {
                throw error(column + " is required. Enter 0 for a zero quantity.");
            }
            return quantity;

        }

        public Double optionalQuantity(String column) {

            Double value = optionalFiniteNumber(column);
            if (value != null && value < 0) {
                throw error(column + " must be non-negative.");
            }
            return value;

        }

        /** Projected inventory may be negative when backlog is represented by a stock deficit. */
        public double projectedStock(String column) {

            Double value = optionalFiniteNumber(column);
            if (value == null) {
                throw error(column + " is required. Enter 0 for a zero quantity.");
            }
            return value;

        }

        /** Lê um número opcional com sinal, que deve ser finito quando informado. */
        Double optionalFiniteNumber(String column) {

            Object value = cells.get(column);
            if (value == null) {
                return null;
            }
            double quantity;
            try {
                quantity = value instanceof Number numberValue ? numberValue.doubleValue()
                        : Double.parseDouble(value.toString());
            } catch (NumberFormatException exception) {
                throw error(column + " must be a finite number.");
            }
            if (!Double.isFinite(quantity)) {
                throw error(column + " must be a finite number.");
            }
            return quantity;

        }

        public <T> T resolve(String column, Map<String, T> matches) {

            String id = id(column);
            T match = matches.get(id);
            if (match == null) {
                throw error("Unknown " + column + " " + id + ".");
            }
            return match;

        }

        public IllegalArgumentException error(String message) {

            return new IllegalArgumentException(sheet + " row " + number + ": " + message);

        }

    }

}
