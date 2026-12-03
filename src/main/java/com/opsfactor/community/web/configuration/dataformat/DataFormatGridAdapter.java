package com.opsfactor.community.web.configuration.dataformat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Converts the existing AgGridDTO view contract into tabular export rows. This
 * shared adapter preserves view-column order and labels without changing report
 * controllers or their JSON response. Rows are materialized one at a time.
 */
final class DataFormatGridAdapter {

    private record Column(String header, String field) { }

    private DataFormatGridAdapter() {

    }

    static boolean supports(Class<?> type) {

        for (Class<?> candidate = type; candidate != null; candidate = candidate.getSuperclass()) {
            if (candidate.getSimpleName().equals("AgGridDTO")) {
                return true;
            }
        }
        return false;

    }

    static List<List<Object>> matrix(Object grid, ObjectMapper mapper) throws IOException {

        return matrix(grid, mapper, false, Locale.ENGLISH);

    }

    static List<List<Object>> matrix(Object grid, ObjectMapper mapper, boolean nativeDates) throws IOException {

        return matrix(grid, mapper, nativeDates, Locale.ENGLISH);

    }

    /** Localiza somente rótulos conhecidos, preservando campos e valores do relatório. */
    static List<List<Object>> matrix(Object grid, ObjectMapper mapper, boolean nativeDates, Locale locale) throws IOException {

        Object data = property(grid, "data");
        Object definitions = property(grid, "columnDefs");
        if (!(data instanceof List<?> records) || !(definitions instanceof List<?>)) {
            throw new IOException("A report export requires AgGridDTO data and columnDefs lists.");
        }
        List<Column> columns = new ArrayList<>();
        collectColumns(definitions, "", columns, locale);
        Set<String> headers = new HashSet<>();
        List<Object> headerRow = new ArrayList<>();
        for (Column column : columns) {
            String label = headers.add(column.header) ? column.header : column.header + " (" + column.field + ")";
            if (!label.equals(column.header) && !headers.add(label)) {
                throw new IOException("Duplicate report export column: " + label);
            }
            headerRow.add(label);
        }
        return new AbstractList<>() {
            @Override
            public int size() {

                return records.size() + 1;

            }

            @Override
            public List<Object> get(int index) {

                if (index == 0) {
                    return headerRow;
                }
                JsonNode record = mapper.valueToTree(records.get(index - 1));
                List<Object> row = new ArrayList<>(columns.size());
                for (Column column : columns) {
                    JsonNode value = record.get(column.field);
                    if (value == null) {
                        value = record;
                        for (String part : column.field.split("\\.")) {
                            value = value == null || value.isNull() ? null : value.get(part);
                        }
                    }
                    Object original;
                    try { original = nativeDates ? DataFormatTemporalValues.value(mapper, records.get(index - 1), column.field) : null; }
                    catch (IOException exception) { throw new IllegalArgumentException("Cannot read report date: " + column.field, exception); }
                    if (DataFormatTemporalValues.isDate(original)) row.add(original);
                    else if (value == null || value.isNull()) row.add(null);
                    else if (value.isTextual()) row.add(value.textValue());
                    else if (value.isBoolean()) row.add(value.booleanValue());
                    // Preserve approximate versus exact numbers until the file codec writes them.
                    else if (value.isNumber()) row.add(value.numberValue());
                    else throw new IllegalArgumentException("Report column is not scalar: " + column.field);
                }
                return row;

            }
        };

    }

    private static void collectColumns(Object definitions, String parent, List<Column> result, Locale locale) throws IOException {

        if (!(definitions instanceof List<?> columns)) {
            throw new IOException("Invalid report column definitions.");
        }
        for (Object definition : columns) {
            Object children = property(definition, "children");
            String label = (String) property(definition, "headerName");
            String field = (String) property(definition, "field");
            if (label != null && "pt".equals(locale.getLanguage())) label = portugueseLabel(label, field);
            String path = parent.isBlank() ? label : parent + " / " + label;
            if (children instanceof List<?> nested && !nested.isEmpty()) {
                collectColumns(nested, path == null ? parent : path, result, locale);
            } else if (field != null && !field.isBlank()) {
                result.add(new Column(label == null || label.isBlank() ? field : path, field));
            }
        }

    }

    /** Rótulos fixos dos relatórios de alterações e distribuição; nomes de clientes permanecem como recebidos. */
    private static String portugueseLabel(String label, String field) {

        return switch (label) {
            case "Destination Location" -> "locationId".equals(field) ? "Localidade de destino" : label;
            case "Material" -> "materialId".equals(field) ? "Material" : label;
            case "Prioritary Origin Id" -> "prioritaryOriginId".equals(field) ? "ID da origem prioritária" : label;
            case "Lead Time (days) From Prioritary Origin" -> "leadTimeFromPrioritaryOrigin".equals(field) ? "Prazo da origem prioritária (dias)" : label;
            case "Delivery Date From Prioritary Origin" -> "dateAfterLeadTimeFromPrioritaryOrigin".equals(field) ? "Data de entrega da origem prioritária" : label;
            case "Base Material UOM" -> "baseUom".equals(field) ? "Unidade de base do material" : label;
            case "Current Inventory at Destination" -> "currentInventory".equals(field) ? "Estoque atual no destino" : label;
            case "Projected Inventory after Lead Time" -> "projectedInventoryAtDateAfterLeadTime".equals(field) ? "Estoque projetado após o prazo" : label;
            case "Alternative Origin Location" -> "alternativeOriginLocationId".equals(field) ? "Localidade de origem alternativa" : label;
            case "Alternative Origin Priority" -> "alternativeOriginPriority".equals(field) ? "Prioridade da origem alternativa" : label;
            case "Alternative Origin Lead Time (days)" -> "alternativeOriginLeadTime".equals(field) ? "Prazo da origem alternativa (dias)" : label;
            case "Alternative Origin Delivery Date" -> "alternativeOriginDeliveryDate".equals(field) ? "Data de entrega da origem alternativa" : label;
            case "Alternative Origin Current Inventory" -> "alternativeOriginCurrentInventory".equals(field) ? "Estoque atual na origem alternativa" : label;
            case "Alternative Origin Free Inventory" -> "alternativeOriginFreeInventory".equals(field) ? "Estoque livre na origem alternativa" : label;
            case "Document Id" -> "documentId".equals(field) ? "ID do documento" : label;
            case "Reference Date" -> "referenceDate".equals(field) ? "Data de referência" : label;
            case "Sellout document UOM" -> "uomId".equals(field) ? "Unidade do documento de sell-out" : label;
            case "Sellin document UOM" -> "uomId".equals(field) ? "Unidade do documento de sell-in" : label;
            case "Quantity (in sellout document UOM)" -> "quantity".equals(field) ? "Quantidade na unidade do documento de sell-out" : label;
            case "Quantity (in sellin document UOM)" -> "quantity".equals(field) ? "Quantidade na unidade do documento de sell-in" : label;
            case "Total Value" -> "totalValue".equals(field) ? "Valor total" : label;
            case "Discounts" -> "discounts".equals(field) ? "Descontos" : label;
            case "Tax" -> "tax".equals(field) ? "Imposto" : label;
            case "Cost of Sales" -> "cost".equals(field) ? "Custo das vendas" : label;
            case "Plan / User / View / Date and Time of Change" -> field == null ? "Plano / Usuário / Visão / Data e hora da alteração" : label;
            case "Demand Plan Id" -> "demandPlanId".equals(field) ? "ID do plano de demanda" : label;
            case "User Id" -> "userId".equals(field) ? "ID do usuário" : label;
            case "User View Id" -> "viewName".equals(field) ? "ID da visão do usuário" : label;
            case "Date/Time of Change" -> "planningBookInputDateTime".equals(field) ? "Data e hora da alteração" : label;
            case "Planning Book Line / Key Figure / Period / Uom / Input Value" -> field == null ? "Linha do livro / Indicador / Período / Unidade / Valor informado" : label;
            case "Key Figure" -> "demandPlanKeyFigure".equals(field) || "planningBookKeyFigure".equals(field) ? "Indicador" : label;
            case "Planning Book Line" -> "planningBookLineDescription".equals(field) ? "Linha do livro de planejamento" : label;
            case "Reference Period" -> "referenceDateTime".equals(field) ? "Período de referência" : label;
            case "Planning Book Uom Id" -> "planningBookUomId".equals(field) ? "ID da unidade do livro de planejamento" : label;
            case "Old Value" -> "oldValue".equals(field) || "planningBookOldValue".equals(field) ? "Valor anterior" : label;
            case "New Value" -> "newValue".equals(field) || "planningBookNewValue".equals(field) ? "Novo valor" : label;
            case "Demand Plan Adjustment by DFU / Period" -> field == null ? "Ajuste do plano de demanda por DFU / período" : label;
            case "Location Id" -> "demandPlanLocationId".equals(field) ? "ID da localidade" : label;
            case "Material Id" -> "demandPlanMaterialId".equals(field) || "materialId".equals(field) ? "ID do material" : label;
            case "Demand Planning UOM Id" -> "demandPlanUomId".equals(field) ? "ID da unidade do planejamento de demanda" : label;
            case "Origin / Destination / Material" -> field == null ? "Origem / Destino / Material" : label;
            case "Origin Location Id" -> "originLocationId".equals(field) ? "ID da localidade de origem" : label;
            case "Destination Location Id" -> "destinationLocationId".equals(field) ? "ID da localidade de destino" : label;
            case "Material Description" -> "materialDescription".equals(field) ? "Descrição do material" : label;
            case "Base UOM" -> "baseUomId".equals(field) ? "Unidade de base" : label;
            case "Expedition UOM" -> "deploymentUomId".equals(field) ? "Unidade de expedição" : label;
            case "Transfer UOM" -> "transferUomId".equals(field) ? "Unidade de transferência" : label;
            case "Replenishment Type - Origin" -> "replenishmentTypeOrigin".equals(field) ? "Tipo de reposição - origem" : label;
            case "Replenishment Type - Destination" -> "replenishmentTypeDestination".equals(field) ? "Tipo de reposição - destino" : label;
            case "Reorder Model" -> field == null ? "Modelo de reposição" : label;
            case "Operating Model" -> "operatingModel".equals(field) ? "Modelo operacional" : label;
            case "Safety / Target Stock" -> "safetyOrTargetStock".equals(field) ? "Estoque de segurança / alvo" : label;
            case "MOQ/Lot Size UOM" -> "moqAndLotSizeUom".equals(field) ? "Unidade da quantidade mínima / lote" : label;
            case "Minimum Order Quantity" -> "minimumOrderQuantity".equals(field) ? "Quantidade mínima do pedido" : label;
            case "Lot Size (multiple)" -> "lotSize".equals(field) ? "Tamanho do lote (múltiplo)" : label;
            case "Emission/Delivery Dates" -> field == null ? "Datas de emissão / entrega" : label;
            case "Suggested Emission" -> "suggestedEmissionDate".equals(field) ? "Emissão sugerida" : label;
            case "Expected Delivery Date" -> "expectedReceiptDate".equals(field) ? "Data de entrega esperada" : label;
            case "Inventory in Base UOM" -> field == null ? "Estoque na unidade de base" : label;
            case "On-Hand Inventory at Destination" -> "baseOnHandInventoryDestination".equals(field) || "deploymentOnHandInventoryDestination".equals(field) || "transferOnHandInventoryDestination".equals(field) ? "Estoque disponível no destino" : label;
            case "Free Inventory at Destination at End of Current Period - Unconstrained" -> "baseUnconstrainedEndOfPeriodFreeInventoryDestination".equals(field) || "deploymentUnconstrainedEndOfPeriodFreeInventoryDestination".equals(field) || "transferUnconstrainedEndOfPeriodFreeInventoryDestination".equals(field) ? "Estoque livre no destino ao fim do período atual - sem restrição" : label;
            case "On-Hand Inventory at Origin" -> "baseOnHandInventoryOrigin".equals(field) || "deploymentOnHandInventoryOrigin".equals(field) || "transferOnHandInventoryOrigin".equals(field) ? "Estoque disponível na origem" : label;
            case "Free Inventory at Origin at End of Current Period - Unconstrained" -> "baseUnconstrainedEndOfPeriodFreeInventoryOrigin".equals(field) || "deploymentUnconstrainedEndOfPeriodFreeInventoryOrigin".equals(field) || "transferUnconstrainedEndOfPeriodFreeInventoryOrigin".equals(field) ? "Estoque livre na origem ao fim do período atual - sem restrição" : label;
            case "Unconstrained Replenishment in Base UOM" -> field == null ? "Reposição sem restrição na unidade de base" : label;
            case "Total Suggested Requisition to Destination" -> "baseUnconstrainedRequisition".equals(field) || "deploymentUnconstrainedRequisition".equals(field) || "transferUnconstrainedRequisition".equals(field) ? "Requisição total sugerida ao destino" : label;
            case "Original Suggested Requisition to Destination" -> "baseUnconstrainedOriginalRequisition".equals(field) || "deploymentUnconstrainedOriginalRequisition".equals(field) || "transferUnconstrainedOriginalRequisition".equals(field) ? "Requisição original sugerida ao destino" : label;
            case "Requisition Adjustments" -> "baseUnconstrainedAdjustmentRequisition".equals(field) || "deploymentUnconstrainedAdjustmentRequisition".equals(field) || "transferUnconstrainedAdjustmentRequisition".equals(field) ? "Ajustes de requisição" : label;
            case "Transfer/Sellin Outbound Orders to Destination" -> "baseConstrainedSellinAndTransferOrders".equals(field) || "baseUnconstrainedSellinAndTransferOrders".equals(field) || "deploymentConstrainedSellinAndTransferOrders".equals(field) || "deploymentUnconstrainedSellinAndTransferOrders".equals(field) || "transferUnconstrainedSellinAndTransferOrders".equals(field) ? "Pedidos de saída de transferência / sell-in para o destino" : label;
            case "Sellout Outbound Orders At Origin" -> "baseConstrainedSelloutOrdersOrigin".equals(field) || "baseUnconstrainedSelloutOrdersOrigin".equals(field) || "deploymentConstrainedSelloutOrdersOrigin".equals(field) || "deploymentUnconstrainedSelloutOrdersOrigin".equals(field) || "transferUnconstrainedSelloutOrdersOrigin".equals(field) ? "Pedidos de saída de sell-out na origem" : label;
            case "Sellout Outbound Orders At Destination (over lead time)" -> "baseUnconstrainedSelloutOrdersDestinationOverLeadTime".equals(field) || "deploymentUnconstrainedSelloutOrdersDestinationOverLeadTime".equals(field) || "transferUnconstrainedSelloutOrdersDestinationOverLeadTime".equals(field) ? "Pedidos de saída de sell-out no destino (durante o lead time)" : label;
            case "Demand Plan At Destination (over lead time)" -> "baseUomDemandPlanDestinationOverLeadTime".equals(field) || "deploymentUomDemandPlanDestinationOverLeadTime".equals(field) || "transferUomDemandPlanDestinationOverLeadTime".equals(field) ? "Plano de demanda no destino (durante o lead time)" : label;
            case "Production Orders at Origin" -> "baseUnconstrainedProductionOrdersAtOrigin".equals(field) || "deploymentUnconstrainedProductionOrdersAtOrigin".equals(field) || "transferUnconstrainedProductionOrdersAtOrigin".equals(field) ? "Ordens de produção na origem" : label;
            case "Constrained Replenishment in Base UOM" -> field == null ? "Reposição com restrição na unidade de base" : label;
            case "Suggested Requisition to Destination" -> "baseConstrainedRequisition".equals(field) || "deploymentConstrainedRequisition".equals(field) ? "Requisição sugerida ao destino" : label;
            case "Inventory in Expedition UOM" -> field == null ? "Estoque na unidade de expedição" : label;
            case "Unconstrained Replenishment in Expedition UOM" -> field == null ? "Reposição sem restrição na unidade de expedição" : label;
            case "Constrained Replenishment in Expedition UOM" -> field == null ? "Reposição com restrição na unidade de expedição" : label;
            case "Inventory in Transfer UOM" -> field == null ? "Estoque na unidade de transferência" : label;
            case "Unconstrained Replenishment in Transfer UOM" -> field == null ? "Reposição sem restrição na unidade de transferência" : label;
            case "Constrained Replenishment in Transfer UOM" -> field == null ? "Reposição com restrição na unidade de transferência" : label;
            default -> label;
        };

    }

    private static Object property(Object bean, String name) throws IOException {

        try {
            Field field = bean.getClass().getField(name);
            return field.get(bean);
        } catch (ReflectiveOperationException exception) {
            throw new IOException("Invalid AgGridDTO property: " + name, exception);
        }

    }
}
