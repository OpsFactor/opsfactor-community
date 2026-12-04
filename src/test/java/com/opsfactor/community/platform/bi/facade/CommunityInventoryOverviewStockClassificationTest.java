package com.opsfactor.community.platform.bi.facade;

import org.junit.jupiter.api.Test;

import static com.opsfactor.community.platform.bi.facade.CommunityInventoryOverviewService.classifyFreeStock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CommunityInventoryOverviewStockClassificationTest {

    @Test
    void sumsDfuExcessWithoutOffsettingTheExcessWithUnusedCapacityElsewhere() {

        var firstSkuLocation = classifyFreeStock(18, 10.0);
        var secondSkuLocation = classifyFreeStock(3, 15.0);

        assertEquals(8.0, firstSkuLocation.excess() + secondSkuLocation.excess());
        assertEquals(13.0, firstSkuLocation.healthy() + secondSkuLocation.healthy());

    }

    @Test
    void rejectsInvalidQuantitiesBeforeClassifyingTheFreeStock() {

        assertThrows(IllegalStateException.class, () -> classifyFreeStock(5, -1.0));
        assertThrows(IllegalStateException.class, () -> classifyFreeStock(5, Double.POSITIVE_INFINITY));
        assertThrows(IllegalStateException.class, () -> classifyFreeStock(Double.NaN, 10.0));

    }

    @Test
    void retainsSignedOrUnclassifiedFreeStockAndSupportsAnExplicitZeroLimit() {

        assertEquals(5.0, classifyFreeStock(5, null).unclassified());
        assertEquals(-5.0, classifyFreeStock(-5, 10.0).unclassified());
        assertEquals(5.0, classifyFreeStock(5, 0.0).excess());

    }

}
