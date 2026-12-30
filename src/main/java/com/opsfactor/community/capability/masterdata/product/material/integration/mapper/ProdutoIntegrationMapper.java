package com.opsfactor.community.capability.masterdata.product.material.integration.mapper;

import com.opsfactor.community.capability.masterdata.product.material.integration.dto.ProdutoIntegrationDataDto;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristic;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristicValue;
import com.opsfactor.community.platform.integration.mapper.IntegrationMapperInterface;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.platform.exception.DataUploadException;
import com.opsfactor.community.platform.exception.MissingDependencyDataUploadException;
import com.opsfactor.community.platform.exception.RequiresEnterpriseVersionException;
import com.opsfactor.community.platform.utility.Constantes;
import com.opsfactor.community.platform.utility.MetodosUtilidade;
import com.opsfactor.community.platform.utility.fileprocessing.ProcessedFileRow;
import org.springframework.stereotype.Component;

import jakarta.annotation.Nullable;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Mapper Community do cadastro operacional de materiais.
 *
 * <p>A classe mantem o nome fisico `Material` porque a entidade legada ainda usa
 * esse conceito, mas o contrato publico novo deve ser lido como material.
 * Caracteristicas dinamicas pertencem ao cadastro mestre Community; filtros e
 * agregadores avancados continuam sujeitos ao recorte de edicao.</p>
 */
@Component
public class ProdutoIntegrationMapper implements IntegrationMapperInterface<ProdutoIntegrationDataDto, ProdutoIntegrationDataDto.ProdutoPrimaryKeyIntegrationDTO,Material, ProdutoIntegrationSupportData> {

    /**
     * Headers publicados para upload/download de materiais Community.
     *
     * <p>A lista contem apenas as colunas fixas. O cabecalho final acrescenta,
     * de forma deterministica, as caracteristicas cadastradas no support data.</p>
     */
    public static final List<String> processedFileHeaders = List.of(
        "Id",
        "Description",
        "Active (True/False or 1/0) : Default = True if empty",
        "Lifecycle Stage ('Not Launched', 'New', 'Regular', 'Discontinued')",
        "Introduction Date",
        "Discontinuation Date",
        "Default Unit of Measure (SNP)",
        "Sales Unit of Measure (DP)",
        "Default Transfer Unit of Measure (Supply Planning)",
        "Operational Model ('MTS', 'MTO') : Default = MTS if empty");

    /**
     * Retorna a ordem oficial das colunas processadas em arquivo.
     */

    /** Retorna os rótulos das colunas fixas na mesma ordem do layout canônico. */
    public List<String> getProcessedFileHeaders(Locale locale) {

        return switch (locale.toLanguageTag()) {
            case "en" -> processedFileHeaders;
            case "pt-BR" -> List.of(
                    "Código", "Descrição", "Ativo (True/False ou 1/0): padrão True quando vazio",
                    "Estágio do ciclo de vida ('Not Launched', 'New', 'Regular', 'Discontinued')",
                    "Data de introdução", "Data de descontinuação", "Unidade de medida padrão (SNP)",
                    "Unidade de medida de venda (DP)", "Unidade de medida padrão para transferência (Supply Planning)",
                    "Modelo operacional ('MTS', 'MTO'): padrão MTS quando vazio");
            default -> throw new IllegalArgumentException("Unsupported interface locale: " + locale);
        };

    }

    @Override
    public ProdutoIntegrationDataDto getDtoWithoutPrimaryKeyFromEntity(Material produto) {
        
        return ProdutoIntegrationDataDto.builder()
                .description(produto.getDescricao())
                .active(produto.getAtivoCadastrado())
                .lifecycleStage(produto.getEstagioCicloVidaCadastrado())
                .operationalModel(produto.getModeloOperacionalCadastrado())
                .introductionDate(produto.getDataIntroducao())
                .discontinuationDate(produto.getDataDescontinuacao())
                .defaultUomId((produto.getUnidadeMedidaPadraoCadastrado() == null) ? null : produto.getUnidadeMedidaPadraoCadastrado().getId())
                .salesUomId((produto.getUnidadeMedidaVendasCadastrado() == null) ? null : produto.getUnidadeMedidaVendasCadastrado().getId())
                .transferUomId((produto.getUnidadeMedidaTransferenciaCadastrado() == null) ? null : produto.getUnidadeMedidaTransferenciaCadastrado().getId())
                .valueByCharacteristic(produto.getMapaProdutoAtributo().entrySet().stream()
                        .collect(Collectors.toMap(
                                entry -> entry.getKey().getId(),
                                entry -> entry.getValue().getAtributo())))
                .build();
        
    }

    @Override
    public ProdutoIntegrationDataDto.ProdutoPrimaryKeyIntegrationDTO getPrimaryKeyDtoFromEntity(Material produto) {
        return new ProdutoIntegrationDataDto.ProdutoPrimaryKeyIntegrationDTO(
                produto.getId());
    }

    @Override
    public Material createNewEntityWithPrimaryKeyFromPrimaryKeyDTO(
            ProdutoIntegrationDataDto.ProdutoPrimaryKeyIntegrationDTO dto,
            ProdutoIntegrationSupportData supportData) {
        
        return new Material(dto.id);
        
    }
    
    @Override
    public void updateEntityNonPrimaryFieldsFromDTO(
            Material produto,
            ProdutoIntegrationDataDto dto,
            ProdutoIntegrationSupportData supportData,
            @Nullable Map<String,MetodoAtualizacaoCampo> camposASobrecrever) {
        
        // seta campos simples ------------------------------------------------------------------------
        if (isUpdateableField("description", camposASobrecrever)) {
            produto.setDescricao(dto.description);
        }
        if (isUpdateableField("active", camposASobrecrever)) {
            produto.setAtivo(dto.active);
        }
        if (isUpdateableField("lifecycleStage", camposASobrecrever)) {
            produto.setEstagioCicloVida(dto.lifecycleStage);
        }
        if (isUpdateableField("operationalModel", camposASobrecrever)) {
            produto.setModeloOperacional(dto.operationalModel);
        }
        if (isUpdateableField("introductionDate", camposASobrecrever)) {
            produto.setDataIntroducao(dto.introductionDate);
        }
        if (isUpdateableField("discontinuationDate", camposASobrecrever)) {
            produto.setDataDescontinuacao(dto.discontinuationDate);
        }
        // seta campos que fazem referência a unidades de medida ------------------------------------------------------------------------
        if (isUpdateableField("defaultUomId", camposASobrecrever)) {
            if (dto.defaultUomId == null) {
                produto.setUnidadeMedidaPadrao(null);
            } else {
                UnitOfMeasure unidadeMedidaDefault = Optional.ofNullable(
                        supportData.unidadeMedidaMap
                                .get(dto.defaultUomId))
                        .orElseThrow(() -> new MissingDependencyDataUploadException("Default Unit of Measure " + dto.defaultUomId + " not found", dto));
                produto.setUnidadeMedidaPadrao(unidadeMedidaDefault);
            }
        }
        
        if (isUpdateableField("salesUomId", camposASobrecrever)) {
            if (dto.salesUomId == null) {
                produto.setUnidadeMedidaVendas(null);
            } else {
                UnitOfMeasure unidadeMedidaVendas = Optional.ofNullable(
                        supportData.unidadeMedidaMap
                                .get(dto.salesUomId))
                        .orElseThrow(() -> new MissingDependencyDataUploadException("Sales Unit of Measure " + dto.salesUomId + " not found", dto));
                produto.setUnidadeMedidaVendas(unidadeMedidaVendas);
            }
        }
        
        if (isUpdateableField("transferUomId", camposASobrecrever)) {
            if (dto.transferUomId == null) {
                produto.setUnidadeMedidaTransferencia(null);
            } else {
                UnitOfMeasure unidadeMedidaTransferencia = Optional.ofNullable(
                        supportData.unidadeMedidaMap
                                .get(dto.transferUomId))
                        .orElseThrow(() -> new MissingDependencyDataUploadException("Transfer Unit of Measure " + dto.transferUomId + " not found", dto));
                produto.setUnidadeMedidaTransferencia(unidadeMedidaTransferencia);
            }
        }

        /*
         * O DTO compartilhado precisa reconhecer os dois campos para que a
         * borda Community produza erro funcional, em vez de ignorar um
         * payload Enterprise de COGS por material.
         */
        if (dto.fiscalCode != null && !dto.fiscalCode.isBlank()) {
            throw new RequiresEnterpriseVersionException("Material fiscal code");
        }
        if (dto.unitCogs != null || dto.unitCogsUnitOfMeasureId != null) {
            throw new RequiresEnterpriseVersionException("Material unit COGS");
        }
        
        /*
         * Mantem a semantica do legado: chave ausente nao altera o valor;
         * chave presente com null limpa o valor; chave presente com texto
         * cria ou atualiza a linha do aggregate.
         */
        Map<String, String> valorPorCaracteristica = dto.valueByCharacteristic == null
                ? Map.of()
                : dto.valueByCharacteristic;
        for (MaterialCharacteristic caracteristicaProduto : supportData.getCaracteristicaProdutoList()) {
            if (isUpdateableField(caracteristicaProduto.getId(), camposASobrecrever)
                    && valorPorCaracteristica.containsKey(caracteristicaProduto.getId())) {
                String valorCaracteristica = valorPorCaracteristica.get(caracteristicaProduto.getId());
                produto.setValorCaracteristica(
                        caracteristicaProduto,
                        valorCaracteristica == null ? "" : valorCaracteristica);
            }
        }
                
    }

    @Override
    public ProcessedFileRow convertEntityToProcessedFileRow(Material entity, ProdutoIntegrationSupportData supportData) {
        
        ProcessedFileRow linhaArquivo = new ProcessedFileRow();
        linhaArquivo.addContent(entity.getId());
        linhaArquivo.addContent(entity.getDescricao());
        linhaArquivo.addContent(entity.getAtivoCadastrado());
        linhaArquivo.addContent(entity.getEstagioCicloVidaCadastrado());
        linhaArquivo.addContent(entity.getDataIntroducao());
        linhaArquivo.addContent(entity.getDataDescontinuacao());
        linhaArquivo.addContent((entity.getUnidadeMedidaPadraoCadastrado() == null) ? null : entity.getUnidadeMedidaPadraoCadastrado().getId());
        linhaArquivo.addContent((entity.getUnidadeMedidaVendasCadastrado() == null) ? null : entity.getUnidadeMedidaVendasCadastrado().getId());
        linhaArquivo.addContent((entity.getUnidadeMedidaTransferenciaCadastrado() == null) ? null : entity.getUnidadeMedidaTransferenciaCadastrado().getId());
        linhaArquivo.addContent(entity.getModeloOperacionalCadastrado());

        for (MaterialCharacteristic caracteristicaProduto : supportData.getCaracteristicaProdutoList()) {
            MaterialCharacteristicValue valorCaracteristicaProduto =
                    entity.getMapaProdutoAtributo().get(caracteristicaProduto);
            linhaArquivo.addContent(
                    valorCaracteristicaProduto == null
                            ? ""
                            : valorCaracteristicaProduto.getAtributo());
        }
        
        return linhaArquivo;

    }

    /**
     * Implementacao customizada para acrescentar as caracteristicas de
     * material como colunas dinamicas a direita do layout fixo.
     *
     * @param supportData
     * @return
     */
    @Override
    public List<ProcessedFileRow> getFileHeaderRows(ProdutoIntegrationSupportData supportData) {
        
        ProcessedFileRow processedFileRow = new ProcessedFileRow();

        // adiciona colunas-base ao header
        for (String nomeHeader : getProcessedFileHeaders(Locale.ENGLISH)) {
            processedFileRow.addContent(nomeHeader);
        }

        for (MaterialCharacteristic caracteristicaProduto : supportData.getCaracteristicaProdutoList()) {
            processedFileRow.addContent(caracteristicaProduto.getDescricao());
        }
        
        // retorna lista de 1 só elemento (apenas 1 linha cabeçalho)
        return List.of(processedFileRow);
        
    }

    /** Acrescenta os nomes de características cadastradas após as colunas fixas traduzidas. */
    @Override
    public List<ProcessedFileRow> getFileHeaderRows(ProdutoIntegrationSupportData supportData, Locale locale) {

        ProcessedFileRow header = new ProcessedFileRow();
        getProcessedFileHeaders(locale).forEach(header::addContent);
        for (MaterialCharacteristic characteristic : supportData.getCaracteristicaProdutoList()) {
            header.addContent(characteristic.getDescricao());
        }
        return List.of(header);

    }

    @Override
    public ProdutoIntegrationDataDto getDtoWithoutPrimaryKeyFromProcessedFileRow(ProcessedFileRow processedFileRow, ProdutoIntegrationSupportData supportData) {
        
        String id = processedFileRow.getColumnValueAsString(0);
        String description = processedFileRow.getColumnValueAsString(1);
        Boolean active = processedFileRow.getColumnValueAsBoolean(2);
        Constantes.StatusProduto lifecycleStage = MetodosUtilidade.getValorEnumDeJsonProperty(Constantes.StatusProduto.class, processedFileRow.getColumnValueAsString(3));
        LocalDateTime introductionDate = processedFileRow.getColumnValueAsLocalDateTime(4);
        LocalDateTime discontinuationDate = processedFileRow.getColumnValueAsLocalDateTime(5);
        String defaultUomId = processedFileRow.getColumnValueAsString(6);
        String salesUomId = processedFileRow.getColumnValueAsString(7);
        String transferUomId = processedFileRow.getColumnValueAsString(8);
        Constantes.SNPModeloOperacional operationalModel = MetodosUtilidade.getValorEnumDeJsonProperty(
                Constantes.SNPModeloOperacional.class,
                processedFileRow.getColumnValueAsString(9));
        
        // requer campo id no mínimo
        if (id == null) throw new DataUploadException("Id cannot be empty");
                
        ProdutoIntegrationDataDto dto = ProdutoIntegrationDataDto.builder()
                .description(description)
                .active(active)
                .lifecycleStage(lifecycleStage)
                .operationalModel(operationalModel)
                .introductionDate(introductionDate) 
                .discontinuationDate(discontinuationDate) 
                .defaultUomId(defaultUomId) 
                .salesUomId(salesUomId) 
                .transferUomId(transferUomId)
                .build();                

        if (!supportData.getCaracteristicaProdutoList().isEmpty()) {
            dto.valueByCharacteristic = new HashMap<>();
            int primeiraColunaCaracteristica = getProcessedFileHeaders(Locale.ENGLISH).size();
            for (int indiceCaracteristica = 0;
                 indiceCaracteristica < supportData.getCaracteristicaProdutoList().size();
                 indiceCaracteristica++) {
                MaterialCharacteristic caracteristicaProduto =
                        supportData.getCaracteristicaProdutoList().get(indiceCaracteristica);
                dto.valueByCharacteristic.put(
                        caracteristicaProduto.getId(),
                        processedFileRow.getColumnValueAsString(
                                primeiraColunaCaracteristica + indiceCaracteristica));
            }
        }

        return dto;
        
    }

    @Override
    public ProdutoIntegrationDataDto.ProdutoPrimaryKeyIntegrationDTO getPrimaryKeyDtoFromProcessedFileRow(ProcessedFileRow processedFileRow, ProdutoIntegrationSupportData supportData) {
        return new ProdutoIntegrationDataDto.ProdutoPrimaryKeyIntegrationDTO(
                processedFileRow.getColumnValueAsString(0));
    }

}
