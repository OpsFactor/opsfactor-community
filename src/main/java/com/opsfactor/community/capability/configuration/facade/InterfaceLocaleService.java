package com.opsfactor.community.capability.configuration.facade;

import com.opsfactor.community.capability.configuration.user.facade.dto.ConfiguracaoUsuarioDTO;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/** Resolve o idioma da interface a partir da preferência pessoal e do padrão global. */
@Service
public class InterfaceLocaleService {

    public static final String DEFAULT_LOCALE_ENVIRONMENT_VARIABLE = "OPSFACTOR_DEFAULT_LOCALE";

    private static final String SCOPE = "user-interface";
    private static final String PARAMETER = "locale";
    private static final Locale BRAZILIAN_PORTUGUESE = Locale.forLanguageTag("pt-BR");

    private final ParametrosGlobaisFacade parametrosGlobaisFacade;
    private final ConfiguracaoUsuarioFacade configuracaoUsuarioFacade;

    public InterfaceLocaleService(ParametrosGlobaisFacade parametrosGlobaisFacade,
                                  ConfiguracaoUsuarioFacade configuracaoUsuarioFacade) {

        this.parametrosGlobaisFacade = parametrosGlobaisFacade;
        this.configuracaoUsuarioFacade = configuracaoUsuarioFacade;

    }

    /** Calcula o padrão disponível também antes da autenticação. */
    public Locale resolveDefaultLocale() {

        String configured = parametrosGlobaisFacade.getParametrosGlobais().getDefaultLocale();
        Locale locale = supportedLocale(configured);
        if (locale != null) return locale;
        locale = supportedLocale(System.getenv(DEFAULT_LOCALE_ENVIRONMENT_VARIABLE));
        return locale != null ? locale : BRAZILIAN_PORTUGUESE;

    }

    /** Recupera a preferência do usuário autenticado ou o padrão global efetivo. */
    public LocalePreference getPreference(String userId) {

        String selected = configuracaoUsuarioFacade.getConfiguredViewDTOList(userId, SCOPE).stream()
                .filter(entry -> PARAMETER.equals(entry.parameter))
                .map(entry -> entry.parameterValue == null ? "" : entry.parameterValue)
                .findFirst().orElse("");
        Locale selectedLocale = supportedLocale(selected);
        Locale effectiveLocale = selectedLocale != null ? selectedLocale : resolveDefaultLocale();
        return new LocalePreference(selectedLocale == null ? null : selectedLocale.toLanguageTag(),
                effectiveLocale.toLanguageTag());

    }

    /** Salva somente a preferência de idioma, preservando os outros parâmetros do usuário. */
    public LocalePreference savePreference(String userId, String selected) {

        validateSelection(selected);
        ConfiguracaoUsuarioDTO entry = new ConfiguracaoUsuarioDTO();
        entry.scope = SCOPE;
        entry.parameter = PARAMETER;
        entry.parameterValue = selected;
        configuracaoUsuarioFacade.saveConfigurationViewDTOList(userId, List.of(entry));
        return getPreference(userId);

    }

    /** Rejeita explicitamente idiomas que não fazem parte do contrato da interface. */
    public static void validateSelection(String selected) {

        if (selected != null && !isSupportedLocale(selected)) {
            throw new IllegalArgumentException("Unsupported interface locale: " + selected);
        }

    }

    /** Indica se o valor informado pode ser salvo como idioma da interface. */
    public static boolean isSupportedLocale(String value) {

        return supportedLocale(value) != null;

    }

    private static Locale supportedLocale(String value) {

        if ("pt-BR".equals(value)) return BRAZILIAN_PORTUGUESE;
        if ("en".equals(value)) return Locale.ENGLISH;
        return null;

    }

    public record LocalePreference(String locale, String effectiveLocale) { }
}
