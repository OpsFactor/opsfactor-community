package com.opsfactor.community.web.restcontroller.dataupload;

import com.opsfactor.community.capability.configuration.facade.InterfaceLocaleService;
import com.opsfactor.community.capability.masterdata.product.material.integration.service.ProdutoIntegrationService;
import com.opsfactor.community.platform.security.login.AuthenticationService;
import com.opsfactor.community.web.restcontroller.dataupload.masterdata.MaterialIntegrationController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class LocalizedFileRequestTest {

    @AfterEach
    void clearRequest() {

        RequestContextHolder.resetRequestAttributes();

    }

    @Test
    void xlsxUsesUserLocaleByDefaultAndExplicitFalseUsesCanonicalLayout() {

        MaterialIntegrationController controller = new MaterialIntegrationController();
        ProdutoIntegrationService integrationService = mock(ProdutoIntegrationService.class);
        AuthenticationService authentication = mock(AuthenticationService.class);
        InterfaceLocaleService locales = mock(InterfaceLocaleService.class);
        when(authentication.currentUserHasAnyRole(anyCollection())).thenReturn(true);
        when(authentication.getAuthenticatedUserId()).thenReturn("user");
        when(locales.getPreference("user")).thenReturn(new InterfaceLocaleService.LocalePreference(null, "pt-BR"));
        when(integrationService.getFullFileContents(Locale.forLanguageTag("pt-BR")))
                .thenReturn(List.of(List.of("Código")));
        when(integrationService.getFullFileContents()).thenReturn(List.of(List.of("Id")));
        ReflectionTestUtils.setField(controller, "authenticationService", authentication);
        ReflectionTestUtils.setField(controller, "interfaceLocaleService", locales);
        ReflectionTestUtils.setField(controller, "integrationService", integrationService);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("format", "xlsx");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertEquals("Código", controller.getFile().getFirst().getFirst());
        request.setParameter("format", " CSV ");
        assertEquals("Código", controller.getFile().getFirst().getFirst());
        request.setParameter("localizedHeaders", "false");
        assertEquals("Id", controller.getFile().getFirst().getFirst());
        request.setParameter("format", "arrow");
        request.removeParameter("localizedHeaders");
        assertEquals("Id", controller.getFile().getFirst().getFirst());
        verify(locales, times(2)).getPreference("user");

    }
}
