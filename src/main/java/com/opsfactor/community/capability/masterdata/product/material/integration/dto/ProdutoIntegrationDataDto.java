package com.opsfactor.community.capability.masterdata.product.material.integration.dto;

import com.opsfactor.community.platform.integration.validation.IntegrationFileColumn;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.opsfactor.community.platform.integration.dto.IntegrationDataDtoAbstract;
import com.opsfactor.community.platform.integration.dto.IntegrationPrimaryKeyDTOAbstract;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.platform.utility.Constantes;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * DTO de data upload Community para materiais.
 *
 * <p>O nome fisico ainda acompanha a entidade `Material`, mas o contrato publico
 * novo deve ser lido como material. Os valores das caracteristicas dinamicas
 * participam do mesmo contrato mestre; as definicoes continuam em seu
 * cadastro proprio.</p>
 */
@SuperBuilder
@AllArgsConstructor // necessário para que NoArgsConstrutor funcione com @Builder
@NoArgsConstructor // necessário para Jackson deserializar objetos
@ToString 
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonIgnoreProperties(ignoreUnknown = true)
public class ProdutoIntegrationDataDto extends IntegrationDataDtoAbstract<ProdutoIntegrationDataDto, ProdutoIntegrationDataDto.ProdutoPrimaryKeyIntegrationDTO, Material> {

    @IntegrationFileColumn(1)
    public String description;
    /** Fiscal classification as text, preserving leading zeroes. */
    public String fiscalCode;
    public Boolean active;
    @IntegrationFileColumn(3)
    public Constantes.StatusProduto lifecycleStage;
    /**
     * Modelo operacional do material para Supply Planning: MTS ou MTO.
     *
     * <p>Quando ausente, o agregado preserva seu fallback historico para
     * MTS. O campo e compartilhado porque e consumido pela politica de
     * estoques Community, sem exigir capability ou tabela Enterprise.</p>
     */
    @IntegrationFileColumn(9)
    public Constantes.SNPModeloOperacional operationalModel;
    @IntegrationFileColumn(4)
    public LocalDateTime introductionDate;
    public LocalDateTime discontinuationDate;
    @IntegrationFileColumn(6)
    public String defaultUomId;
    public String salesUomId;
    @IntegrationFileColumn(8)
    public String transferUomId;

    /**
     * COGS unitario Enterprise do proprio material. O Community conserva o
     * campo para rejeitar payloads privados de forma explicita.
     */
    public Double unitCogs;

    /**
     * Id da UOM cadastrada para {@link #unitCogs}; quando ausente, o runtime
     * Enterprise aplica a regra economica de fallback propria.
     */
    public String unitCogsUnitOfMeasureId;

    /**
     * Valores das caracteristicas cadastradas, indexados pelo id da definicao.
     * O mesmo mapa sustenta JSON e as colunas dinamicas do arquivo mestre.
     */
    public Map<String,String> valueByCharacteristic = new HashMap<>();

    @EqualsAndHashCode
    public static class ProdutoPrimaryKeyIntegrationDTO extends IntegrationPrimaryKeyDTOAbstract<ProdutoPrimaryKeyIntegrationDTO, Material> {

        @IntegrationFileColumn(0)
        public String id;

        @JsonCreator
        public ProdutoPrimaryKeyIntegrationDTO(@JsonProperty("id") String id) {
            this.id = id;
        }

        @Override
        public boolean hasSameKeyAsEntity(Material entity) {
            return entity.getId().equals(this.id);
        }

    }

    /**
     * DTO usado exclusivamente para filtrar desativacao em lote de materiais.
     */
    public static class MaterialDeactivationFilterIntegrationDTO {
        public List<String> id;
    }


}
