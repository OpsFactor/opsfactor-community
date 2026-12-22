package com.opsfactor.community.capability.masterdata.production.billofmaterials.integration.mapper;

import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import java.util.Map;

/**
 * Dados de apoio para resolver BOM, material componente e UOM durante data
 * upload Community.
 */
public class ListaTecnicaComponenteIntegrationSupportData {
    
    public Map<String,UnitOfMeasure> mapaUnidadeMedidaPorId;
    public Map<String,BillOfMaterials> mapaListaTecnicaPorId;
    public Map<String,Material> mapaMaterialPorId;
    
}
