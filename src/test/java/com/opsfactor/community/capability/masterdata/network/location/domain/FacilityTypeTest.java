package com.opsfactor.community.capability.masterdata.network.location.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.FacilityType;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract.TipoLocation;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

/** Regras do tipo físico, incluindo a última barreira antes de inserir ou atualizar por JPA. */
class FacilityTypeTest {

    @Test
    void checksEveryRoleAndFacilityAndAllowsUnclassifiedLocations() {

        var terminals = EnumSet.of(FacilityType.SEAPORT, FacilityType.RIVER_PORT, FacilityType.AIRPORT,
                FacilityType.RAILWAY_TERMINAL, FacilityType.MULTIMODAL_TERMINAL);
        Location location = new Location("LOC-1");
        for (TipoLocation role : TipoLocation.values()) {
            location.updateClassification(role, null);
            location.validateClassification();
            for (FacilityType facility : FacilityType.values()) {
                boolean accepted = switch (role) {
                    case INTERNA -> true;
                    case CLIENTE_FINAL, FORNECEDOR, DISTRIBUIDOR -> !terminals.contains(facility);
                    case PONTO_TRANSBORDO -> terminals.contains(facility);
                    case REGIAO_COMERCIAL -> false;
                };
                location.setFacilityType(facility);
                if (accepted) {
                    location.validateClassification();
                } else {
                    assertThrows(IllegalArgumentException.class, location::validateClassification);
                }
            }
        }

    }

    @Test
    void defaultsToInternalAndPreservesThePreviousPairOnFailure() throws Exception {

        Location location = new Location("PORT");
        location.updateClassification(null, FacilityType.RIVER_PORT);
        assertEquals(TipoLocation.INTERNA, location.getTipoLocation());
        var error = assertThrows(IllegalArgumentException.class,
                () -> location.updateClassification(TipoLocation.PONTO_TRANSBORDO, FacilityType.FACTORY));
        assertTrue(error.getMessage().contains("PORT"));
        assertTrue(error.getMessage().contains("Transshipment Point"));
        assertTrue(error.getMessage().contains("Factory"));
        assertTrue(error.getMessage().contains("River Port"));
        assertEquals(FacilityType.RIVER_PORT, location.getFacilityType());
        assertNull(location.getTipoLocationCadastrada());

        ObjectMapper mapper = new ObjectMapper();
        assertEquals("River Port", mapper.valueToTree(location.getFacilityType()).asText());
        for (FacilityType type : FacilityType.values()) {
            assertEquals(type, mapper.readValue(mapper.writeValueAsString(type), FacilityType.class));
        }

    }
}
