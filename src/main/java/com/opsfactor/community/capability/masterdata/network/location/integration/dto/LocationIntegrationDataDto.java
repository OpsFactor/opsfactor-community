package com.opsfactor.community.capability.masterdata.network.location.integration.dto;

import com.opsfactor.community.platform.integration.validation.IntegrationFileColumn;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.opsfactor.community.platform.integration.dto.IntegrationDataDtoAbstract;
import com.opsfactor.community.platform.integration.dto.IntegrationPrimaryKeyDTOAbstract;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.FacilityType;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.TipoLocation;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.HashMap;
import java.util.Map;

/**
 * DTO de data upload Community para locations operacionais.
 * <p>
 * O Community usa locations em Demand/Supply Planning no nivel material/location.
 * GIS/mapa, estruturas logisticas avancadas, filtros por caracteristicas e
 * capacidade logistica detalhada pertencem ao Enterprise.
 */
@SuperBuilder
@AllArgsConstructor // necessário para que NoArgsConstrutor funcione com @Builder
@NoArgsConstructor // necessário para Jackson deserializar objetos
@ToString 
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonIgnoreProperties(ignoreUnknown = true)
public class LocationIntegrationDataDto extends IntegrationDataDtoAbstract<LocationIntegrationDataDto, LocationIntegrationDataDto.LocationPrimaryKeyIntegrationDTO, Location> {

    @IntegrationFileColumn(1)
    public String description;
    @IntegrationFileColumn(2)
    public Boolean active;
    @IntegrationFileColumn(3)
    public TipoLocation locationType;
    @IntegrationFileColumn(13)
    public FacilityType facilityType;
    @IntegrationFileColumn(4)
    public String country;
    @IntegrationFileColumn(5)
    public String state;
    @IntegrationFileColumn(6)
    public String city;
    public Double latitude;
    public Double longitude;
    @IntegrationFileColumn(8)
    public Boolean availableInProductionPlanningBook;
    @IntegrationFileColumn(9)
    public Boolean availableInSupplyPlanningBook;
    @IntegrationFileColumn(10)
    public Boolean finiteProductionCapacity;
    @IntegrationFileColumn(11)
    public String defaultSNPUomId;
    public String expeditionUomId;
    /**
     * Identificador do cabeçalho de grupo econômico associado à location.
     *
     * <p>O campo permanece no contrato compartilhado para overlays Enterprise.
     * O Community não permite configurá-lo pela integração pública, pois os
     * fluxos que administram essa associação são uma capability Enterprise.</p>
     */
    public String economicGroupId;
    /** Taxpayer ID for planned taxes. Blank selects the internal default on internal locations only. */
    public String taxEntityId;
    /**
     * Identificador da location usada como referencia para os parametros de
     * material/location desta location.
     */
    @IntegrationFileColumn(7)
    public String referenceLocationForProductLocationParameters;
    @IntegrationFileColumn(12)
    public Boolean safetyStockConsiderIndirectDemand;
    public Integer orderFulfillmentTimeDays;

    /**
     * Valores das caracteristicas cadastradas, indexados pelo id da definicao.
     * O mesmo mapa sustenta JSON e as colunas dinamicas do arquivo mestre.
     */
    public Map<String,String> valueByCharacteristic = new HashMap<>();

    @EqualsAndHashCode
    public static class LocationPrimaryKeyIntegrationDTO extends IntegrationPrimaryKeyDTOAbstract<LocationPrimaryKeyIntegrationDTO, Location> {

        @IntegrationFileColumn(0)
        public String id;

        @JsonCreator
        public LocationPrimaryKeyIntegrationDTO(@JsonProperty("id") String id) {
            this.id = id;
        }

        @Override
        public boolean hasSameKeyAsEntity(Location entity) {
            return entity.getId().equals(this.id);
        }

    }
    
}
