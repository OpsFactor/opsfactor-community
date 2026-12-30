package com.opsfactor.community.capability.masterdata.network.location.repository;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.TipoLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** A alteração é avaliada sobre as duas pontas do lote, com uma consulta por conjunto. */
class LocationTransportRoleTest {

    private final LocationRepository repository = mock(LocationRepository.class, CALLS_REAL_METHODS);

    @Test
    void rejectsSharedAndVersionedLanesAndSkipsUnchangedRoles() {

        Location origin = new Location("O");
        origin.updateClassification(TipoLocation.FORNECEDOR, null);
        repository.validateTransportRoles(List.of(origin));
        verify(repository, never()).findVersionedLaneEndpoints(anyCollection());
        origin.updateClassification(TipoLocation.PONTO_TRANSBORDO, null);

        var pairs = List.<Object[]>of(new Object[]{"O", "D"});
        when(repository.findSharedLaneEndpoints(Set.of("O"))).thenReturn(pairs);
        assertThrows(IllegalArgumentException.class, () -> repository.validateTransportRoles(List.of(origin)));
        when(repository.findVersionedLaneEndpoints(Set.of("O"))).thenReturn(pairs);
        assertThrows(IllegalArgumentException.class, () -> repository.validateTransportRoles(List.of(origin)));
        verify(repository, times(1)).findSharedLaneEndpoints(Set.of("O"));

    }

    @Test
    void lastTerminalCannotDisappearButCanMoveInTheSameBatch() {

        Location origin = new Location("O");
        origin.setTipoLocation(TipoLocation.PONTO_TRANSBORDO);
        origin.updateClassification(TipoLocation.INTERNA, null);
        Location destination = new Location("D");
        when(repository.findTransportLegEndpoints(Set.of("O"))).thenReturn(
                List.<Object[]>of(new Object[]{"LEG-1", "O", "D", TipoLocation.PONTO_TRANSBORDO, null}));
        var failure = assertThrows(IllegalArgumentException.class, () -> repository.validateTransportRoles(List.of(origin)));
        assertTrue(failure.getMessage().contains("LEG-1"));
        destination.updateClassification(TipoLocation.PONTO_TRANSBORDO, null);
        repository.validateTransportRoles(List.of(origin, destination));
        verify(repository, times(2)).findTransportLegEndpoints(Set.of("O"));

    }
}
