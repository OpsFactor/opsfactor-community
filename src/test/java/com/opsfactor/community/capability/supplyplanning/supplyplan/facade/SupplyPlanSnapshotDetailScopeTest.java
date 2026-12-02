package com.opsfactor.community.capability.supplyplanning.supplyplan.facade;

import com.opsfactor.community.capability.configuration.user.projection.ConfiguredViewProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.DFU;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.FiltroDFUProjection;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SupplyPlanSnapshotDetailScopeTest {

    @Test
    void readsOnlyRequestedLeavesInTheAuthorizedLocation() {

        ConfiguredViewProjection view = mock(ConfiguredViewProjection.class);
        FiltroDFUProjection filtro = mock(FiltroDFUProjection.class);
        Location local = new Location("A");
        Location outro = new Location("B");
        Produto primeiro = new Produto("MAT-1");
        Produto segundo = new Produto("MAT-2");
        Produto foraDoLocal = new Produto("MAT-3");
        when(view.getDfuProjectionFiltrado()).thenReturn(filtro);
        when(filtro.getDFUs()).thenReturn(List.of(new DFU(primeiro, local), new DFU(segundo, local), new DFU(foraDoLocal, outro)));

        assertEquals(Set.of(primeiro, segundo), SupplyPlanFacade.resolveMateriaisParaDetalheSupply(
                view, local, List.of("MAT-1", "MAT-2", "MAT-1")));
        assertEquals(Set.of(primeiro), SupplyPlanFacade.resolveMateriaisParaDetalheSupply(
                view, local, List.of("MAT-1")));
        assertThrows(IllegalArgumentException.class, () -> SupplyPlanFacade.resolveMateriaisParaDetalheSupply(
                view, local, List.of("MAT-1", "MAT-3")));
        assertThrows(IllegalArgumentException.class, () -> SupplyPlanFacade.resolveMateriaisParaDetalheSupply(
                view, local, List.of()));

    }
}
