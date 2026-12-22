package com.opsfactor.community.capability.transactionaldata.common.aggregation.projection;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import lombok.Builder;
import lombok.Getter;

/**
 * Implementacao simples do agregado quantitativo por material/UOM.
 */
@Builder
@Getter
public class AggregatedByMaterialUOMImpl implements AggregatedByMaterialUOM {

    private Material material;
    private UnitOfMeasure uom;
    
    private Double totalQuantity;
    
}
