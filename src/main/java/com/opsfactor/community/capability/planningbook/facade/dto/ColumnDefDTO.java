package com.opsfactor.community.capability.planningbook.facade.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;
import java.util.Locale;

/**
 * Definicao de coluna enviada ao front para renderizacao do Planning Book.
 * <p>
 * No Community as colunas representam dimensoes material/location, periodos e
 * key figures padrao. Configuracoes avancadas de apresentacao por
 * caracteristica ou posicao pertencem ao Enterprise.
 */

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ColumnDefDTO {

    // Campo tecnico usado pelo front para identificar a coluna.
    public String field;
    // Nome de exibicao quando diferente do identificador tecnico.
    public String name;
    public Boolean dataColumn;
    /** Posição e janela reais; não pressupõem granularidade única da grade. */
    public Integer periodIndex;
    public String bucketSize;
    public String startDateTime;
    public String endDateTime;
    // Classe visual opcional calculada pelo backend/front para celulas especiais.
    public String cellClass;
    // material ou location, para o back-end diferenciar inputs de dados.
    public String dimension;
    public String width;
    public Boolean enableCellEdit;
    public Boolean enableFiltering;
    public Boolean enableSorting;
    public Boolean enableHiding;
    public Boolean enablePinning;
    public Boolean pinnedLeft;

    /**
     * Retorna o cabeçalho de workbook no idioma solicitado, preservando nomes
     * de características cadastradas e os campos canônicos do DTO.
     */
    public String workbookHeader(Locale locale) {

        String canonicalName = name != null && !name.isBlank() ? name : field;
        if (!"pt-BR".equals(locale.toLanguageTag()) || field == null) {
            return canonicalName;
        }
        // Confira também o nome canônico: uma característica não deve ser
        // traduzida apenas porque seu identificador coincide com um campo fixo.
        return switch (field) {
            case "locationId" -> "Location Id".equals(canonicalName) ? "Código da localidade" : canonicalName;
            case "locationDescription" -> "Location Description".equals(canonicalName) ? "Descrição da localidade" : canonicalName;
            case "materialId" -> "Material Id".equals(canonicalName) ? "Código do material" : canonicalName;
            case "materialDescription" -> "Material Description".equals(canonicalName) ? "Descrição do material" : canonicalName;
            case "keyFigure" -> "Key Figure".equals(canonicalName) ? "Indicador" : canonicalName;
            case "uom" -> "UOM".equals(canonicalName) ? "Unidade de medida" : canonicalName;
            case "Average Historical Sales" -> "Average Historical Sales".equals(canonicalName) ? "Média histórica de vendas" : canonicalName;
            default -> canonicalName;
        };

    }

}
