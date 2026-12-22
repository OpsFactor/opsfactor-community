package com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.dto;

import com.opsfactor.community.platform.integration.validation.IntegrationFileColumn;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.opsfactor.community.platform.integration.dto.IntegrationDataDtoAbstract;
import com.opsfactor.community.platform.integration.dto.IntegrationPrimaryKeyDTOAbstract;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasureConversion;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

/**
 * DTO de data upload Community para conversoes globais entre unidades de
 * medida.
 */
@SuperBuilder
@AllArgsConstructor // necessário para que NoArgsConstrutor funcione com @Builder
@NoArgsConstructor // necessário para Jackson deserializar objetos
@ToString 
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonIgnoreProperties(ignoreUnknown = true)
public class ConversaoUnidadeIntegrationDataDto extends IntegrationDataDtoAbstract<ConversaoUnidadeIntegrationDataDto, ConversaoUnidadeIntegrationDataDto.ConversaoUnidadePrimaryKeyIntegrationDTO, UnitOfMeasureConversion> {

    @IntegrationFileColumn(2)
    public Double originQuantity;
    @IntegrationFileColumn(3)
    public Double targetQuantity;

    @EqualsAndHashCode
    public static class ConversaoUnidadePrimaryKeyIntegrationDTO extends IntegrationPrimaryKeyDTOAbstract<ConversaoUnidadePrimaryKeyIntegrationDTO, UnitOfMeasureConversion> {

        @IntegrationFileColumn(0)
        public String originUomId;
        @IntegrationFileColumn(1)
        public String targetUomId;

        @JsonCreator
        public ConversaoUnidadePrimaryKeyIntegrationDTO(
                @JsonProperty("originUomId") String originUomId,
                @JsonProperty("targetUomId") String targetUomId) {
            this.originUomId = originUomId;
            this.targetUomId = targetUomId;
        }

        @Override
        public boolean hasSameKeyAsEntity(UnitOfMeasureConversion entity) {
            return entity.getUnidadeMedidaOrigem().getId().equals(this.originUomId)
                    && entity.getUnidadeMedidaDestino().getId().equals(this.targetUomId);
        }

    }

}
