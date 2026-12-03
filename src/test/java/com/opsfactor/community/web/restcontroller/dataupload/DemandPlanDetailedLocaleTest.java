package com.opsfactor.community.web.restcontroller.dataupload;

import com.opsfactor.community.capability.configuration.facade.InterfaceLocaleService;
import com.opsfactor.community.capability.demandplanning.export.DemandPlanDetailedExportService;
import com.opsfactor.community.platform.security.login.AuthenticationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DemandPlanDetailedLocaleTest {

    @AfterEach
    void clearRequest() {

        RequestContextHolder.resetRequestAttributes();

    }

    @Test
    void translatesCsvForTheCurrentUserButPreservesCanonicalStructuredResponses() {

        var service = mock(DemandPlanDetailedExportService.class);
        var locale = mock(InterfaceLocaleService.class);
        var authentication = mock(AuthenticationService.class);
        var controller = new DemandPlanDetailedExportController();
        ReflectionTestUtils.setField(controller, "demandPlanDetailedExportService", service);
        ReflectionTestUtils.setField(controller, "interfaceLocaleService", locale);
        ReflectionTestUtils.setField(controller, "authenticationService", authentication);
        when(authentication.getAuthenticatedUserId()).thenReturn("owner");
        when(locale.getPreference("owner")).thenReturn(new InterfaceLocaleService.LocalePreference("pt-BR", "pt-BR"));
        List<List<Object>> rows = List.of(List.of("Location Id", "Product Id",
                "Date (represents the end of each period : month/week/day)", "Unit of Measure Id",
                "Baseline Quantity", "New Products Quantity", "Uplift Quantity", "Adjustment Quantity"),
                List.of("LOC", "SKU", "2026-01-31", "EA", 1, 2, 3, 4));
        when(service.getFile(42L)).thenReturn(rows);
        var request = new MockHttpServletRequest();
        request.setParameter("format", "csv");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(controller.getDemandPlanDetailedFile(42L).getFirst().getFirst()).isEqualTo("Código da localidade");
        request.setParameter("localizedHeaders", "false");
        assertThat(controller.getDemandPlanDetailedFile(42L)).isSameAs(rows);
        request.setParameter("format", "arrow");
        request.removeParameter("localizedHeaders");
        assertThat(controller.getDemandPlanDetailedFile(42L)).isSameAs(rows);
        verify(locale, times(1)).getPreference("owner");

    }
}
