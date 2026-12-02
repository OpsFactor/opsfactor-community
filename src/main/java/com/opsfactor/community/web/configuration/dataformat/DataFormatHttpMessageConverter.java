package com.opsfactor.community.web.configuration.dataformat;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractGenericHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Function;

/**
 * Adds binary/table representations to Spring's normal DTO pipeline. Jackson stays
 * responsible for JSON, status messages and error envelopes. Multipart uploads keep
 * their existing argument resolver and template mapper.
 */
public final class DataFormatHttpMessageConverter extends AbstractGenericHttpMessageConverter<Object> {

    /** Optional per-request headers for DTOs whose file labels differ from their API field names. */
    public static final String CANONICAL_HEADERS_ATTRIBUTE = DataFormatHttpMessageConverter.class.getName() + ".canonicalHeaders";
    public static final String DISPLAY_HEADERS_ATTRIBUTE = DataFormatHttpMessageConverter.class.getName() + ".displayHeaders";

    private final ObjectMapper objectMapper;
    private final DataFormatCodec codec;
    private final String defaultFieldSeparator;
    private final DataFormatPolicy policy;
    private final Function<HttpServletRequest, Locale> reportLocale;

    public DataFormatHttpMessageConverter(ObjectMapper objectMapper) {

        this(objectMapper, ",");

    }

    public DataFormatHttpMessageConverter(ObjectMapper objectMapper, String defaultFieldSeparator) {

        this(objectMapper, defaultFieldSeparator, new DataFormatPolicy());

    }

    public DataFormatHttpMessageConverter(ObjectMapper objectMapper, String defaultFieldSeparator, DataFormatPolicy policy) {

        this(objectMapper, defaultFieldSeparator, policy, request -> Locale.ENGLISH);

    }

    public DataFormatHttpMessageConverter(ObjectMapper objectMapper, String defaultFieldSeparator, DataFormatPolicy policy,
                                          Function<HttpServletRequest, Locale> reportLocale) {

        super(java.util.Arrays.stream(DataFormat.values()).filter(format -> format != DataFormat.JSON && policy.supports(format))
                .map(format -> format == DataFormat.CSV ? new MediaType("text", "csv", StandardCharsets.UTF_8)
                        : MediaType.parseMediaType(format.mediaType())).toArray(MediaType[]::new));
        this.objectMapper = objectMapper;
        this.codec = new DataFormatCodec(objectMapper);
        this.defaultFieldSeparator = defaultFieldSeparator;
        this.policy = policy;
        this.reportLocale = reportLocale;

    }

    @Override
    protected boolean supports(Class<?> clazz) {

        return Collection.class.isAssignableFrom(clazz) || clazz.getSimpleName().equals("IntegrationDto")
                || DataFormatGridAdapter.supports(clazz)
                || String.class.isAssignableFrom(clazz) || Map.class.isAssignableFrom(clazz)
                || clazz.getSimpleName().equals("ResponseDTO");

    }

    @Override
    public boolean canWrite(Class<?> clazz, MediaType mediaType) {

        HttpServletRequest request = currentRequest();
        // Explicit opt-in preserves legacy matrix/JSON responses even if an old
        // downloader sent Accept: application/vnd...sheet before requesting JSON.
        if (request == null || request.getParameter("format") == null || !supports(clazz)
                || !DataFormatNegotiationStrategy.isDataPath(request.getRequestURI())) {
            return false;
        }
        return super.canWrite(clazz, mediaType);

    }

    @Override
    public boolean canWrite(Type type, Class<?> clazz, MediaType mediaType) {

        return canWrite(clazz, mediaType);

    }

    @Override
    public boolean canRead(Class<?> clazz, MediaType mediaType) {

        return (Collection.class.isAssignableFrom(clazz) || clazz.getSimpleName().equals("IntegrationDto"))
                && isBinaryInput(mediaType) && policy.supports(formatFor(mediaType));

    }

    @Override
    public boolean canRead(Type type, Class<?> contextClass, MediaType mediaType) {

        if (!isBinaryInput(mediaType) || !policy.supports(formatFor(mediaType))) {
            return false;
        }
        JavaType javaType = DataFormatTypes.resolve(objectMapper, type, contextClass, null);
        return Collection.class.isAssignableFrom(javaType.getRawClass()) || javaType.getRawClass().getSimpleName().equals("IntegrationDto");

    }

    @Override
    public Object read(Type type, Class<?> contextClass, HttpInputMessage inputMessage) throws IOException {

        JavaType javaType = DataFormatTypes.resolve(objectMapper, type, contextClass, null);
        try {
            return codec.read(inputMessage.getBody(), javaType, formatFor(inputMessage.getHeaders().getContentType()));
        } catch (IllegalArgumentException exception) {
            throw new HttpMessageNotReadableException("The integration payload does not match its declared DTO schema.", exception, inputMessage);
        }

    }

    @Override
    protected Object readInternal(Class<?> clazz, HttpInputMessage inputMessage) throws IOException {

        return read(clazz, null, inputMessage);

    }

    @Override
    protected void writeInternal(Object body, Type type, HttpOutputMessage outputMessage) throws IOException {

        // Save confirmations and error DTOs are not tabular datasets. Keep those
        // replies JSON even when the caller selected a binary extraction format.
        if (!(body instanceof Collection<?>) && !body.getClass().getSimpleName().equals("IntegrationDto")
                && !DataFormatGridAdapter.supports(body.getClass())) {
            outputMessage.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            objectMapper.writeValue(outputMessage.getBody(), body);
            return;
        }
        DataFormat format = formatFor(outputMessage.getHeaders().getContentType());
        JavaType javaType = DataFormatTypes.resolve(objectMapper, type, null, body);
        HttpServletRequest request = currentRequest();
        if (DataFormatGridAdapter.supports(body.getClass())) {
            boolean localize = request != null && !"false".equalsIgnoreCase(request.getParameter("localizedHeaders"))
                    && (format == DataFormat.CSV || format == DataFormat.XLSX);
            Locale locale = localize ? reportLocale.apply(request) : Locale.ENGLISH;
            body = DataFormatGridAdapter.matrix(body, objectMapper, format == DataFormat.XLSX, locale);
            javaType = objectMapper.getTypeFactory().constructCollectionType(List.class,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Object.class));
        }
        Map<String, String> options = new LinkedHashMap<>();
        if (request != null) {
            for (String name : new String[]{"fieldSeparator", "decimalSeparator", "csvDelimiter", "csvDecimalSeparator",
                    "csvLineEnding", "csvIncludeHeaders"}) {
                String value = request.getParameter(name);
                if (value != null) {
                    options.put(name, value);
                }
            }
        }
        options.putIfAbsent("fieldSeparator", defaultFieldSeparator);
        // Preparation rejects hierarchical flat-file exports before a response body
        // or attachment header exists, allowing the normal Spring error pipeline.
        Object canonicalHeaders = request == null ? null : request.getAttribute(CANONICAL_HEADERS_ATTRIBUTE);
        Object displayHeaders = request == null ? null : request.getAttribute(DISPLAY_HEADERS_ATTRIBUTE);
        DataFormatCodec.PreparedWrite prepared;
        if (canonicalHeaders == null && displayHeaders == null) {
            prepared = codec.prepareWrite(body, javaType, format, options);
        } else if (canonicalHeaders instanceof List<?> canonical && displayHeaders instanceof List<?> display
                && canonical.stream().allMatch(String.class::isInstance)
                && display.stream().allMatch(String.class::isInstance)) {
            prepared = codec.prepareWrite(body, javaType, format, options,
                    canonical.stream().map(String.class::cast).toList(),
                    display.stream().map(String.class::cast).toList());
        } else {
            throw new IOException("Invalid localized header metadata");
        }
        // File names describe the resource, without API/authentication/transport prefixes.
        String resourcePath = request == null ? "data"
                : request.getRequestURI().substring(request.getContextPath().length());
        resourcePath = resourcePath.replaceFirst("^/api/secured/(?:data(?:upload)?/(?:json/|file/)?)?", "");
        String resourceName = resourcePath.replaceAll("[^a-zA-Z0-9_-]+", "-").replaceAll("^-+|-+$", "");
        outputMessage.getHeaders().setContentDisposition(ContentDisposition.attachment()
                .filename(resourceName + "." + format.extension(), StandardCharsets.UTF_8).build());
        try {
            prepared.writeTo(outputMessage.getBody());
        } catch (IllegalArgumentException exception) {
            throw new HttpMessageNotWritableException("Cannot export the selected integration schema as " + format + ".", exception);
        }

    }

    private static boolean isBinaryInput(MediaType mediaType) {

        return mediaType != null && (mediaType.isCompatibleWith(MediaType.parseMediaType("application/vnd.apache.arrow.stream"))
                || mediaType.isCompatibleWith(MediaType.parseMediaType("application/vnd.apache.parquet")));

    }

    private static DataFormat formatFor(MediaType mediaType) {

        for (DataFormat format : DataFormat.values()) {
            if (mediaType != null && mediaType.isCompatibleWith(MediaType.parseMediaType(format.mediaType()))) {
                return format;
            }
        }
        throw new IllegalArgumentException("Unsupported integration media type: " + mediaType);

    }

    private static HttpServletRequest currentRequest() {

        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;

    }
}
