package com.opsfactor.community.capability.masterdata.classification.characteristic.integration;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristic;

import java.util.Map;

/**
 * Support data da carga Enterprise de valores de caracteristica por material.
 */
public class MaterialCharacteristicValueIntegrationSupportData {

    /**
     * Materiais Community indexados por id.
     */
    public Map<String, Material> materialPorId;

    /**
     * Caracteristicas Enterprise de material indexadas por id.
     */
    public Map<String, MaterialCharacteristic> materialCharacteristicById;

}
