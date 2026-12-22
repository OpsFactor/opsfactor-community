package com.opsfactor.community.capability.configuration.integration.mapper;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;

import java.util.Map;

/**
 * Dados de apoio para mapear a carga material-location Community.
 *
 * <p>A entidade fisica de material ainda e {@link Material}, mas o mapa exposto
 * para o mapper usa a nomenclatura funcional nova: material.</p>
 */
public class ParametrosMaterialLocationIntegrationSupportData {
    
    public Map<String,Material> mapaMaterialPorId;
    public Map<String,Location> mapaLocationPorId;
    public Map<String,UnitOfMeasure> mapaUnidadeMedidaPorId;
    
}
