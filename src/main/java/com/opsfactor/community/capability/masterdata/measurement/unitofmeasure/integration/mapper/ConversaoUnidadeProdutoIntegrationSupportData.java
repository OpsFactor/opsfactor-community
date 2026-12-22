package com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.mapper;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import lombok.Builder;

import java.util.Map;

/**
 * Dados de apoio para resolver material e UOMs usadas por conversoes de
 * unidade especificas de material no Community.
 */
@Builder
public class ConversaoUnidadeProdutoIntegrationSupportData {
    public Map<String, Material> materialPorId;
    public Map<String, UnitOfMeasure> uomPorId;
}
