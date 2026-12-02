package com.opsfactor.community.capability.configuration.facade;

import com.opsfactor.community.capability.configuration.domain.ParametrosGlobais;
import com.opsfactor.community.capability.configuration.user.facade.dto.ConfiguracaoUsuarioDTO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InterfaceLocaleServiceTest {

    @Test
    void userPreferenceOverridesGlobalDefaultAndDoesNotReadGlobalParameters() {

        ParametrosGlobaisFacade globals = mock(ParametrosGlobaisFacade.class);
        ConfiguracaoUsuarioFacade preferences = mock(ConfiguracaoUsuarioFacade.class);
        ConfiguracaoUsuarioDTO selected = new ConfiguracaoUsuarioDTO();
        selected.parameter = "locale";
        selected.parameterValue = "en";
        when(preferences.getConfiguredViewDTOList("user", "user-interface")).thenReturn(List.of(selected));

        var result = new InterfaceLocaleService(globals, preferences).getPreference("user");

        assertEquals("en", result.locale());
        assertEquals("en", result.effectiveLocale());
        verifyNoInteractions(globals);

    }

    @Test
    void missingPreferenceInheritsGlobalAndInvalidSelectionIsRejected() {

        ParametrosGlobaisFacade globals = mock(ParametrosGlobaisFacade.class);
        ParametrosGlobais parameters = new ParametrosGlobais();
        parameters.setDefaultLocale("pt-BR");
        when(globals.getParametrosGlobais()).thenReturn(parameters);
        ConfiguracaoUsuarioFacade preferences = mock(ConfiguracaoUsuarioFacade.class);
        when(preferences.getConfiguredViewDTOList("user", "user-interface")).thenReturn(List.of());
        InterfaceLocaleService service = new InterfaceLocaleService(globals, preferences);

        assertNull(service.getPreference("user").locale());
        assertEquals("pt-BR", service.getPreference("user").effectiveLocale());
        assertThrows(IllegalArgumentException.class, () -> service.savePreference("user", "fr"));
        verify(preferences, never()).saveConfigurationViewDTOList(anyString(), anyList());

    }

    @Test
    void restoringDefaultWritesOnlyTheCurrentUsersLocalePreference() {

        ParametrosGlobaisFacade globals = mock(ParametrosGlobaisFacade.class);
        ParametrosGlobais parameters = new ParametrosGlobais();
        parameters.setDefaultLocale("en");
        when(globals.getParametrosGlobais()).thenReturn(parameters);
        ConfiguracaoUsuarioFacade preferences = mock(ConfiguracaoUsuarioFacade.class);
        when(preferences.getConfiguredViewDTOList("user", "user-interface")).thenReturn(List.of());

        var result = new InterfaceLocaleService(globals, preferences).savePreference("user", null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ConfiguracaoUsuarioDTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(preferences).saveConfigurationViewDTOList(eq("user"), captor.capture());
        assertEquals(1, captor.getValue().size());
        assertEquals("locale", captor.getValue().getFirst().parameter);
        assertNull(captor.getValue().getFirst().parameterValue);
        assertEquals("en", result.effectiveLocale());

    }

    @Test
    void globalLocaleTakesPrecedenceAndMissingOrInvalidGlobalUsesEnvironmentThenBrazilianPortuguese() {

        ParametrosGlobaisFacade globals = mock(ParametrosGlobaisFacade.class);
        ParametrosGlobais parameters = new ParametrosGlobais();
        when(globals.getParametrosGlobais()).thenReturn(parameters);
        InterfaceLocaleService service = new InterfaceLocaleService(globals, mock(ConfiguracaoUsuarioFacade.class));

        // The optional test property allows exercising distinct process environments in CI.
        String expected = System.getProperty("opsfactor.locale.test.expected",
                "en".equals(System.getenv("OPSFACTOR_DEFAULT_LOCALE")) ? "en" : "pt-BR");
        parameters.setDefaultLocale(null);
        assertEquals(expected, service.resolveDefaultLocale().toLanguageTag());
        parameters.setDefaultLocale("unsupported");
        assertEquals(expected, service.resolveDefaultLocale().toLanguageTag());
        parameters.setDefaultLocale("en");
        assertEquals("en", service.resolveDefaultLocale().toLanguageTag());
        parameters.setDefaultLocale("pt-BR");
        assertEquals("pt-BR", service.resolveDefaultLocale().toLanguageTag());

    }
}
