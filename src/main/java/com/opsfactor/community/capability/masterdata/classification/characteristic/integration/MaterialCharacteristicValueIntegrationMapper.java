package com.opsfactor.community.capability.masterdata.classification.characteristic.integration;

import com.opsfactor.community.platform.integration.mapper.IntegrationMapperInterface;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.platform.exception.MissingDependencyDataUploadException;
import com.opsfactor.community.platform.utility.fileprocessing.ProcessedFileRow;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristic;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristicValue;
import com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationSupportData;
import jakarta.annotation.Nullable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mapper Enterprise da carga de valores de caracteristica por material.
 */
@Component
public class MaterialCharacteristicValueIntegrationMapper implements IntegrationMapperInterface<
        com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto,
        com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO,
        MaterialCharacteristicValue,
        MaterialCharacteristicValueIntegrationSupportData> {

    /**
     * Headers do arquivo Enterprise de valores de caracteristica por material.
     */

    /** Mantém a ordem do layout ao apresentar os títulos no idioma selecionado. */
    @Override
    public List<String> getProcessedFileHeaders(Locale locale) {

        return switch (locale.toLanguageTag()) {
            case "pt-BR" -> List.of(
                    "Código do material",
                    "Código da característica de material",
                    "Valor da característica");
            default -> List.of(
                    "Material Id",
                    "Material Characteristic Id",
                    "Characteristic Value");
        };

    }


    @Override
    public com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto getDtoWithoutPrimaryKeyFromEntity(
            MaterialCharacteristicValue entity) {

        return com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.builder()
                .characteristicValue(entity.getAtributo())
                .build();

    }

    @Override
    public com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO getPrimaryKeyDtoFromEntity(
            MaterialCharacteristicValue entity) {

        return new com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO(
                entity.getProduto().getId(),
                entity.getCaracteristicaProduto().getId());

    }

    @Override
    public MaterialCharacteristicValue createNewEntityWithPrimaryKeyFromPrimaryKeyDTO(
            com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO dto,
            MaterialCharacteristicValueIntegrationSupportData supportData) {

        Material material = getMaterial(dto, supportData);
        MaterialCharacteristic caracteristicaProduto = getCaracteristicaProduto(dto, supportData);

        MaterialCharacteristicValue valorCaracteristicaProduto =
                new MaterialCharacteristicValue();
        valorCaracteristicaProduto.setValorCaracteristicaProdutoCompositeKey(
                new MaterialCharacteristicValue.ValorCaracteristicaProdutoCompositeKey(
                        material,
                        caracteristicaProduto));
        return valorCaracteristicaProduto;

    }

    @Override
    public void updateEntityNonPrimaryFieldsFromDTO(
            MaterialCharacteristicValue entity,
            com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto dto,
            MaterialCharacteristicValueIntegrationSupportData supportData,
            @Nullable Map<String, MetodoAtualizacaoCampo> camposASobrecrever) {

        entity.setAtributo(
                com.opsfactor.community.capability.masterdata.classification.characteristic.integration.CharacteristicValueIntegrationValidation.getNormalizedAttributeValue(
                        dto.characteristicValue,
                        entity.getCaracteristicaProduto()));

    }

    @Override
    public ProcessedFileRow convertEntityToProcessedFileRow(
            MaterialCharacteristicValue entity,
            MaterialCharacteristicValueIntegrationSupportData supportData) {

        ProcessedFileRow linhaArquivo = new ProcessedFileRow();
        linhaArquivo.addContent(entity.getProduto().getId());
        linhaArquivo.addContent(entity.getCaracteristicaProduto().getId());
        linhaArquivo.addContent(entity.getAtributo());
        return linhaArquivo;

    }

    @Override
    public com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto getDtoWithoutPrimaryKeyFromProcessedFileRow(
            ProcessedFileRow processedFileRow,
            MaterialCharacteristicValueIntegrationSupportData supportData) {

        return com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.builder()
                .characteristicValue(processedFileRow.getColumnValueAsString(2))
                .build();

    }

    @Override
    public com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO getPrimaryKeyDtoFromProcessedFileRow(
            ProcessedFileRow processedFileRow,
            MaterialCharacteristicValueIntegrationSupportData supportData) {

        return new com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO(
                processedFileRow.getColumnValueAsString(0),
                processedFileRow.getColumnValueAsString(1));

    }

    private Material getMaterial(
            com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO dto,
            MaterialCharacteristicValueIntegrationSupportData supportData) {

        validaPrimaryKeyESupportData(dto, supportData);

        Material material = supportData.materialPorId.get(dto.materialId);
        if (material == null) {
            throw new MissingDependencyDataUploadException(
                    "Material " + dto.materialId + " not found for material characteristic value",
                    dto);
        }
        return material;

    }

    private MaterialCharacteristic getCaracteristicaProduto(
            com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO dto,
            MaterialCharacteristicValueIntegrationSupportData supportData) {

        validaPrimaryKeyESupportData(dto, supportData);

        MaterialCharacteristic caracteristicaProduto =
                supportData.materialCharacteristicById.get(dto.materialCharacteristicId);
        if (caracteristicaProduto == null) {
            throw new MissingDependencyDataUploadException(
                    "Material characteristic "
                            + dto.materialCharacteristicId
                            + " not found for material characteristic value",
                    dto);
        }
        return caracteristicaProduto;

    }

    private void validaPrimaryKeyESupportData(
            com.opsfactor.community.capability.masterdata.classification.characteristic.integration.MaterialCharacteristicValueIntegrationDataDto.MaterialCharacteristicValuePrimaryKeyIntegrationDTO dto,
            MaterialCharacteristicValueIntegrationSupportData supportData) {

        if (dto == null || dto.materialId == null || dto.materialId.isBlank()) {
            throw new IllegalArgumentException("Material id is required for material characteristic value.");
        }
        if (dto.materialCharacteristicId == null || dto.materialCharacteristicId.isBlank()) {
            throw new IllegalArgumentException("Material characteristic id is required for material characteristic value.");
        }
        if (supportData == null
                || supportData.materialPorId == null
                || supportData.materialCharacteristicById == null) {
            throw new IllegalStateException(
                    "Material characteristic value support data requires materials and material characteristics.");
        }

    }

}
