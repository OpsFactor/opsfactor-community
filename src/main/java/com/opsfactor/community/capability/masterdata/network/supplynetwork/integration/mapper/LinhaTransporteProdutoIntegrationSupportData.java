package com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.mapper;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import java.util.Map;

/**
 * Dados de apoio para resolver versao de malha, locations, material e UOMs na
 * carga Community de linhas de transporte por material.
 */
public class LinhaTransporteProdutoIntegrationSupportData {
 
    public Map<String,SupplyNetworkVersion> mapaVersaoMalhaPorId;
    public Map<String,Location> mapaLocationOrigemPorId;
    public Map<String,Location> mapaLocationDestinoPorId;
    public Map<String,Material> mapaProdutoPorId;
    public Map<String,UnitOfMeasure> mapaUomLoteMinimoMultiploTransportePorId;
    
}
