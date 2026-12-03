package com.opsfactor.community.capability.demandplanning.export;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Contrato compartilhado da extracao detalhada de Demand Plan.
 *
 * <p>O Community entrega as key figures standard. O Enterprise pode enriquecer
 * o mesmo arquivo com Custom Key Figures sem alterar a rota publica.</p>
 */
public interface DemandPlanDetailedExportService {

    /** Apresenta as colunas fixas sem traduzir identificadores de key figures customizadas. */
    static List<List<Object>> localizeFileHeaders(List<List<Object>> rows, Locale locale) {

        if (!"pt-BR".equals(locale.toLanguageTag())) return rows;
        List<String> english = List.of("Location Id", "Product Id",
                "Date (represents the end of each period : month/week/day)", "Unit of Measure Id",
                "Baseline Quantity", "New Products Quantity", "Uplift Quantity", "Adjustment Quantity");
        List<String> portuguese = List.of("Código da localidade", "Código do material",
                "Data (fim de cada período: mês/semana/dia)", "Código da unidade de medida",
                "Quantidade de base", "Quantidade de novos materiais", "Quantidade de incremento", "Quantidade de ajuste");
        if (rows.isEmpty() || rows.getFirst().size() < english.size()
                || !rows.getFirst().subList(0, english.size()).equals(english)) {
            throw new IllegalStateException("Demand Plan export header does not match its canonical layout");
        }
        List<Object> translatedHeader = new ArrayList<>(rows.getFirst());
        for (int index = 0; index < portuguese.size(); index++) {
            translatedHeader.set(index, portuguese.get(index));
        }
        List<List<Object>> translatedRows = new ArrayList<>(rows);
        translatedRows.set(0, translatedHeader);
        return translatedRows;

    }

    /** Exporta todos os periodos persistidos do Demand Plan. */
    List<List<Object>> getFile(Long demandPlanId);

    /** Exporta somente o bucket que contem a data de referencia. */
    List<List<Object>> getFileByPeriod(Long demandPlanId, LocalDate referenceDate);

}
