package com.opsfactor.community.capability.transactionaldata.sales.saleshistory.projection;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.transactionaldata.common.aggregation.projection.AggregatedDataInterface;

import java.time.LocalDateTime;

/**
 * Interface usada para queries de primeira/ultima data por material.
 * No Community atende vendas sell-out e estoque; pedidos e ordens ficam no Enterprise.
 */
public interface FirstLastByMaterial extends AggregatedDataInterface {
    
    Material getMaterial();

    LocalDateTime getFirstDateTime();
    LocalDateTime getLastDateTime();

}
