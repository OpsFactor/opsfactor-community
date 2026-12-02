package com.opsfactor.community.web.configuration.dataformat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.opsfactor.community.capability.configuration.facade.InterfaceLocaleService;
import com.opsfactor.community.platform.security.login.AuthenticationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.accept.HeaderContentNegotiationStrategy;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import java.util.Locale;

/** Registers shared codecs once; individual integration methods need no format annotations. */
@Configuration
public class DataFormatWebConfiguration implements WebMvcConfigurer {

    private final ObjectMapper objectMapper;
    private final String fieldSeparator;
    private final DataFormatPolicy policy;
    @Autowired
    private InterfaceLocaleService interfaceLocaleService;
    @Autowired
    private AuthenticationService authenticationService;

    public DataFormatWebConfiguration(ObjectMapper objectMapper,
            @Value("${opsfactor.data-integration.csv.field-separator:,}") String fieldSeparator) {

        this(objectMapper, fieldSeparator, new DataFormatPolicy());

    }

    @Autowired
    public DataFormatWebConfiguration(ObjectMapper objectMapper,
            @Value("${opsfactor.data-integration.csv.field-separator:,}") String fieldSeparator, DataFormatPolicy policy) {

        this.objectMapper = objectMapper;
        this.fieldSeparator = fieldSeparator;
        this.policy = policy;

    }

    @Override
    public void configureContentNegotiation(ContentNegotiationConfigurer configurer) {

        configurer.strategies(List.of(new DataFormatNegotiationStrategy(policy), new HeaderContentNegotiationStrategy()));

    }

    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {

        // Keep all standard JSON, String, Resource and multipart converters.
        converters.add(0, new DataFormatHttpMessageConverter(objectMapper, fieldSeparator, policy, request ->
                Locale.forLanguageTag(interfaceLocaleService.getPreference(
                        authenticationService.getAuthenticatedUserId()).effectiveLocale())));

    }
}
