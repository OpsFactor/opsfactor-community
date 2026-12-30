package com.opsfactor.community.capability.masterdata.network.location.integration.mapper;

import com.opsfactor.community.capability.masterdata.network.location.integration.dto.LocationIntegrationDataDto;
import com.opsfactor.community.platform.integration.mapper.IntegrationMapperInterface.MetodoAtualizacaoCampo;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.FacilityType;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.TipoLocation;
import com.opsfactor.community.platform.utility.fileprocessing.ProcessedFileRow;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLane;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.mapper.LinhaTransporteIntegrationMapper;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.integration.dto.LinhaTransporteIntegrationDataDto;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** O arquivo usa os rótulos do contrato JSON e a atualização valida a combinação final. */
class LocationFacilityIntegrationTest {

    private final LocationIntegrationMapper mapper = new LocationIntegrationMapper();
    private final LocationIntegrationSupportData support = LocationIntegrationSupportData.builder()
            .caracteristicaLocationList(List.of())
            .unidadeMedidaMap(new HashMap<>())
            .build();

    @Test
    void preservesPublicNamesAndColumnOrder() {

        Location location = new Location("LOC-1");
        location.updateClassification(TipoLocation.PONTO_TRANSBORDO, FacilityType.RAILWAY_TERMINAL);
        ProcessedFileRow row = mapper.convertEntityToProcessedFileRow(location, support);
        assertEquals("Facility Type", mapper.getProcessedFileHeaders(Locale.ENGLISH).get(13));
        assertEquals("Tipo de instalação", mapper.getProcessedFileHeaders(Locale.forLanguageTag("pt-BR")).get(13));
        assertEquals("Railway Terminal", row.getColumnValueAsString(13));
        assertEquals(FacilityType.RAILWAY_TERMINAL, mapper.getDtoWithoutPrimaryKeyFromEntity(location).facilityType);
        LocationIntegrationDataDto parsed = mapper.getDtoWithoutPrimaryKeyFromProcessedFileRow(row, support);
        assertEquals(FacilityType.RAILWAY_TERMINAL, parsed.facilityType);
        assertEquals(TipoLocation.PONTO_TRANSBORDO, parsed.locationType);

    }

    @Test
    void rejectsATransshipmentPointOnEitherEndpointBeforeWritingTheLane() {

        var mapper = new LinhaTransporteIntegrationMapper();
        for (String terminal : List.of("O", "D")) {
            Location origin = new Location("O");
            Location destination = new Location("D");
            (terminal.equals("O") ? origin : destination).setTipoLocation(TipoLocation.PONTO_TRANSBORDO);
            var lane = new TransportationLane(new TransportationLane.LinhaTransporteCompositeKey(
                    new SupplyNetworkVersion("V"), origin, destination));
            var failure = assertThrows(IllegalArgumentException.class,
                    () -> mapper.updateEntityNonPrimaryFieldsFromDTO(lane,
                            LinhaTransporteIntegrationDataDto.builder().build(), null, null));
            assertTrue(failure.getMessage().contains("Transshipment Point"));
        }

    }

    @Test
    void validatesIgnoredFieldsAndAllowsClearingTheFacility() {

        Location location = new Location("LOC-2");
        location.updateClassification(TipoLocation.PONTO_TRANSBORDO, FacilityType.AIRPORT);
        var change = LocationIntegrationDataDto.builder()
                .locationType(TipoLocation.FORNECEDOR)
                .facilityType(FacilityType.FACTORY)
                .build();
        for (String field : List.of("locationType", "facilityType")) {
            var ignored = Map.of(field, MetodoAtualizacaoCampo.IGNORE);
            assertThrows(IllegalArgumentException.class,
                    () -> mapper.updateEntityNonPrimaryFieldsFromDTO(location, change, support, ignored));
            assertEquals(FacilityType.AIRPORT, location.getFacilityType());
            assertEquals(TipoLocation.PONTO_TRANSBORDO, location.getTipoLocation());
        }
        mapper.updateEntityNonPrimaryFieldsFromDTO(location, change, support, null);
        assertEquals(FacilityType.FACTORY, location.getFacilityType());
        change.facilityType = null;
        mapper.updateEntityNonPrimaryFieldsFromDTO(location, change, support, null);
        assertNull(location.getFacilityType());

    }
}
