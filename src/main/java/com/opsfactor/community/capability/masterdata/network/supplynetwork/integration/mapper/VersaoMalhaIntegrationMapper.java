package com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.mapper;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.dto.VersaoMalhaIntegrationDataDto;
import com.opsfactor.community.platform.integration.mapper.IntegrationMapperInterface;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.platform.exception.DataUploadException;
import com.opsfactor.community.platform.utility.fileprocessing.ProcessedFileRow;
import com.opsfactor.community.platform.utility.fileprocessing.ProcessedFile;
import jakarta.annotation.Nullable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mapper de integracao da versao de malha Community.
 *
 * <p>O contrato preserva os headers legados de `supplynetworkversion`, mas
 * mantem a superficie em dados operacionais minimos: id, descricao, origem
 * padrao para clientes e origem/lead time padrao para materias-primas.</p>
 */
@Component
public class VersaoMalhaIntegrationMapper implements IntegrationMapperInterface<
        VersaoMalhaIntegrationDataDto,
        VersaoMalhaIntegrationDataDto.VersaoMalhaPrimaryKeyIntegrationDTO,
        SupplyNetworkVersion,
        VersaoMalhaIntegrationSupportData> {

    /**
     * Headers publicos do template de versao de malha.
     */
    public static final List<String> processedFileHeaders = List.of(
            "Supply Network Version Id",
            "Supply Network Version Description",
            "Default Origin Location for Clients",
            "Default Origin Location for Raw Materials",
            "Default Origin Location for Raw Materials Lead Time Days");

    /** Mantém a ordem do layout ao apresentar os títulos no idioma selecionado. */
    @Override
    public List<String> getProcessedFileHeaders(Locale locale) {

        return switch (locale.toLanguageTag()) {
            case "pt-BR" -> List.of(
                    "Código da versão da malha de suprimento",
                    "Descrição da versão da malha de suprimento",
                    "Localidade de origem padrão para clientes",
                    "Localidade de origem padrão para matérias-primas",
                    "Lead time da localidade de origem padrão para matérias-primas (dias)");
            default -> processedFileHeaders;
        };

    }


    /**
     * Converte a entidade para DTO omitindo apenas a chave primaria.
     */
    @Override
    public VersaoMalhaIntegrationDataDto getDtoWithoutPrimaryKeyFromEntity(SupplyNetworkVersion entity) {

        return VersaoMalhaIntegrationDataDto.builder()
                .description(entity.getDescricao())
                .defaultClientOriginLocationId(getLocationId(entity.getLocationOrigemPadraoClientes()))
                .defaultRawMaterialOriginLocationId(getLocationId(entity.getLocationOrigemPadraoMateriasPrimas()))
                .defaultRawMaterialOriginLeadTimeDays(entity.getLeadTimeDiasLocationOrigemPadraoMateriasPrimas())
                .build();

    }

    @Override
    public VersaoMalhaIntegrationDataDto.VersaoMalhaPrimaryKeyIntegrationDTO getPrimaryKeyDtoFromEntity(
            SupplyNetworkVersion entity) {

        return new VersaoMalhaIntegrationDataDto.VersaoMalhaPrimaryKeyIntegrationDTO(entity.getId());

    }

    /**
     * Cria a entidade nova apenas com a chave funcional.
     */
    @Override
    public SupplyNetworkVersion createNewEntityWithPrimaryKeyFromPrimaryKeyDTO(
            VersaoMalhaIntegrationDataDto.VersaoMalhaPrimaryKeyIntegrationDTO primaryKeyDto,
            VersaoMalhaIntegrationSupportData supportData) {

        return new SupplyNetworkVersion(primaryKeyDto.supplyNetworkVersionId);

    }

    /**
     * Atualiza os campos nao chave da versao de malha.
     */
    @Override
    public void updateEntityNonPrimaryFieldsFromDTO(
            SupplyNetworkVersion entity,
            VersaoMalhaIntegrationDataDto dto,
            VersaoMalhaIntegrationSupportData supportData,
            @Nullable Map<String, MetodoAtualizacaoCampo> camposASobrecrever) {

        entity.setDescricao(dto.description);
        entity.setLocationOrigemPadraoClientes(
                getOptionalLocation(
                        normalizeOptionalLocationId(dto.defaultClientOriginLocationId),
                        supportData,
                        "defaultClientOriginLocationId",
                        dto));
        entity.setLocationOrigemPadraoMateriasPrimas(
                getOptionalLocation(
                        normalizeOptionalLocationId(dto.defaultRawMaterialOriginLocationId),
                        supportData,
                        "defaultRawMaterialOriginLocationId",
                        dto));
        entity.setLeadTimeDiasLocationOrigemPadraoMateriasPrimas(
                validaLeadTimeDias(dto.defaultRawMaterialOriginLeadTimeDays));

    }

    /**
     * Exporta uma entidade como linha de arquivo na ordem legada.
     */
    @Override
    public ProcessedFileRow convertEntityToProcessedFileRow(
            SupplyNetworkVersion entity,
            VersaoMalhaIntegrationSupportData supportData) {

        ProcessedFileRow processedFileRow = new ProcessedFileRow();
        processedFileRow.addContent(entity.getId());
        processedFileRow.addContent(entity.getDescricao());
        processedFileRow.addContent(getLocationId(entity.getLocationOrigemPadraoClientes()));
        processedFileRow.addContent(getLocationId(entity.getLocationOrigemPadraoMateriasPrimas()));
        processedFileRow.addContent(entity.getLeadTimeDiasLocationOrigemPadraoMateriasPrimas());
        return processedFileRow;

    }

    /**
     * Le os campos nao chave a partir da linha de arquivo.
     */
    @Override
    public VersaoMalhaIntegrationDataDto getDtoWithoutPrimaryKeyFromProcessedFileRow(
            ProcessedFileRow processedFileRow,
            VersaoMalhaIntegrationSupportData supportData) {

        return VersaoMalhaIntegrationDataDto.builder()
                .description(processedFileRow.getColumnValueAsString(1))
                .defaultClientOriginLocationId(processedFileRow.getColumnValueAsString(2))
                .defaultRawMaterialOriginLocationId(processedFileRow.getColumnValueAsString(3))
                .defaultRawMaterialOriginLeadTimeDays(processedFileRow.getColumnValueAsDouble(4))
                .build();

    }

    /**
     * Le a chave da versao de malha a partir da primeira coluna do template.
     */
    @Override
    public VersaoMalhaIntegrationDataDto.VersaoMalhaPrimaryKeyIntegrationDTO getPrimaryKeyDtoFromProcessedFileRow(
            ProcessedFileRow processedFileRow,
            VersaoMalhaIntegrationSupportData supportData) {

        return new VersaoMalhaIntegrationDataDto.VersaoMalhaPrimaryKeyIntegrationDTO(
                processedFileRow.getColumnValueAsString(0));

    }

    /**
     * Valida a estrutura pelo cabecalho, nao pelo tamanho fisico das linhas.
     * XLSX pode omitir celulas opcionais vazias ao fim de cada linha, enquanto
     * uma coluna Delete antecipada pertence ao formato legado incompativel.
     */
    @Override
    public List<VersaoMalhaIntegrationDataDto> convertProcessedFileToDTOList(
            ProcessedFile processedFile, VersaoMalhaIntegrationSupportData supportData) {

        if (processedFile == null || processedFile.getFileRows().isEmpty()) {
            throw new DataUploadException("Supply Network Version file must include its functional header.");
        }
        ProcessedFileRow header = processedFile.getProcessedFileRow(0);
        if (header.getRowSize() < processedFileHeaders.size()) {
            throw new DataUploadException(
                    "Supply Network Version file row must provide "
                            + processedFileHeaders.size()
                            + " functional columns before the optional Delete marker.");
        }
        for (int column = 0; column < processedFileHeaders.size(); column++) {
            String name = header.getColumnValueAsString(column);
            if (name != null && "Delete".equalsIgnoreCase(name.trim())) {
                throw new DataUploadException("Supply Network Version Delete marker must follow the five functional columns.");
            }
        }
        return IntegrationMapperInterface.super.convertProcessedFileToDTOList(processedFile, supportData);

    }

    private static String getLocationId(Location location) {

        return location == null ? null : location.getId();

    }

    private static String normalizeOptionalLocationId(String locationId) {

        if (locationId == null || locationId.isBlank() || locationId.equalsIgnoreCase("null")) {
            return null;
        }
        return locationId;

    }

    private Location getOptionalLocation(
            String locationId,
            VersaoMalhaIntegrationSupportData supportData,
            String fieldName,
            VersaoMalhaIntegrationDataDto dto) {

        if (locationId == null) {
            return null;
        }
        return resolveReference(supportData.mapaLocationPorId, dto, fieldName, locationId, false);

    }

    private static Double validaLeadTimeDias(Double leadTimeDias) {

        if (leadTimeDias == null) {
            return null;
        }
        if (!Double.isFinite(leadTimeDias) || leadTimeDias < 0) {
            throw new IllegalArgumentException(
                    "Default Raw Material Origin Lead Time Days must be finite and non-negative.");
        }
        return leadTimeDias;

    }

}
