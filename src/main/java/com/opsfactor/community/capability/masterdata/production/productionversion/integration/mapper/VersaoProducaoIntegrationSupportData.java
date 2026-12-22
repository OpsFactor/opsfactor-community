package com.opsfactor.community.capability.masterdata.production.productionversion.integration.mapper;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import java.util.Map;

/**
 * Dados de apoio para resolver as dependências da versão de produção durante
 * data upload.
 */
public class VersaoProducaoIntegrationSupportData {
    
    public Map<String,ProductionVersion> mapaVersaoProducaoPorId;
    public Map<String,Location> mapaLocationPorId;
    public Map<String,Routing> mapaRoteiroPorId;
    public Map<String,BillOfMaterials> mapaListaTecnicaPorId;
    
}
