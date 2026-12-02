package com.opsfactor.community.web.restcontroller.configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.opsfactor.community.capability.configuration.facade.InterfaceLocaleService;
import com.opsfactor.community.platform.security.login.AuthenticationService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InterfaceLocaleContractTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void absentAndExplicitNullGlobalLocaleAreDistinguishable() throws Exception {

        var omitted = mapper.readValue("{}", ParametrosGlobaisController.ParametrosGlobaisDTO.class);
        var cleared = mapper.readValue("{\"defaultLocale\":null}", ParametrosGlobaisController.ParametrosGlobaisDTO.class);

        assertFalse(omitted.isDefaultLocaleProvided());
        assertTrue(cleared.isDefaultLocaleProvided());
        assertNull(cleared.getDefaultLocale());
        assertFalse(mapper.writeValueAsString(cleared).contains("defaultLocaleProvided"));

    }

    @Test
    void preferenceUpdateUsesSessionIdentityAndRejectsMissingLocale() throws Exception {

        InterfaceLocaleService service = mock(InterfaceLocaleService.class);
        AuthenticationService authentication = mock(AuthenticationService.class);
        when(authentication.getAuthenticatedUserId()).thenReturn("current-user");
        InterfaceLocaleController controller = new InterfaceLocaleController(service, authentication);

        var exception = assertThrows(ResponseStatusException.class,
                () -> controller.saveLocalePreference(mapper.readTree("{}")));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(service);
        controller.saveLocalePreference(mapper.readTree("{\"locale\":null}"));
        verify(service).savePreference("current-user", null);

    }
}
