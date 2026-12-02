package com.opsfactor.community.web.restcontroller.configuration;

import com.fasterxml.jackson.databind.JsonNode;
import com.opsfactor.community.capability.configuration.facade.InterfaceLocaleService;
import com.opsfactor.community.platform.security.login.AuthenticationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Exposes the installation default and the authenticated user's language preference. */
@RestController
public class InterfaceLocaleController {

    private final InterfaceLocaleService localeService;
    private final AuthenticationService authenticationService;

    public InterfaceLocaleController(InterfaceLocaleService localeService, AuthenticationService authenticationService) {

        this.localeService = localeService;
        this.authenticationService = authenticationService;

    }

    /** Supplies the effective default to the login screen. */
    @GetMapping("api/open/interface-settings")
    public InterfaceSettings getInterfaceSettings() {

        return new InterfaceSettings(localeService.resolveDefaultLocale().toLanguageTag(), List.of("pt-BR", "en"));

    }

    /** Reads the current identity's preference without accepting a user ID from the caller. */
    @GetMapping("api/secured/configuration/user/interface/locale")
    public InterfaceLocaleService.LocalePreference getLocalePreference() {

        return localeService.getPreference(authenticationService.getAuthenticatedUserId());

    }

    /** A null locale explicitly restores the installation default. */
    @PutMapping("api/secured/configuration/user/interface/locale")
    public InterfaceLocaleService.LocalePreference saveLocalePreference(@RequestBody JsonNode body) {

        if (!body.isObject() || !body.has("locale")
                || (!body.get("locale").isNull() && !body.get("locale").isTextual())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A locale string or null is required.");
        }
        String locale = body.get("locale").isNull() ? null : body.get("locale").textValue();
        try {
            return localeService.savePreference(authenticationService.getAuthenticatedUserId(), locale);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }

    }

    public record InterfaceSettings(String defaultLocale, List<String> supportedLocales) { }
}
