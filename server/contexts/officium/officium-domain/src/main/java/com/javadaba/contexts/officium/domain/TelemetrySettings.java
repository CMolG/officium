package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Where a project exports its agent runs as OpenTelemetry traces (card://JAVA-2160). {@code headers} are the
 * collector's credentials: stored encrypted, never read back. {@code exportedUntil} is the watermark: the runs at or
 * before it were delivered. The last attempt's outcome is kept so the owner sees a failing collector.
 */
public record TelemetrySettings(UUID projectId, String endpoint, Map<String, String> headers, Instant exportedUntil,
        Instant lastAttemptAt, Integer lastStatus, String lastError, Instant updatedAt, UUID updatedBy) {

    public static final int MAX_HEADERS = 10;
    public static final int MAX_VALUE_LENGTH = 1_024;
    public static final int MAX_ERROR_LENGTH = 300;
    private static final Pattern HEADER_NAME = Pattern.compile("[A-Za-z0-9-]{1,64}");

    public TelemetrySettings {
        Objects.requireNonNull(projectId, "projectId");
        Objects.requireNonNull(endpoint, "endpoint");
        Objects.requireNonNull(exportedUntil, "exportedUntil");
        headers = headers == null ? Map.of() : Map.copyOf(headers);
        lastError = lastError == null || lastError.length() <= MAX_ERROR_LENGTH
                ? lastError
                : lastError.substring(0, MAX_ERROR_LENGTH);
    }

    /** Refuses more than {@link #MAX_HEADERS} headers, a name that is not a token, or a value that could split one. */
    public static Map<String, String> validHeaders(Map<String, String> headers) {
        if (headers.size() > MAX_HEADERS) {
            throw bad("At most " + MAX_HEADERS + " headers");
        }
        headers.forEach((name, value) -> {
            if (!HEADER_NAME.matcher(name).matches()) {
                throw bad("Header names are 1 to 64 letters, digits or hyphens");
            }
            if (value == null || value.length() > MAX_VALUE_LENGTH || value.indexOf('\r') >= 0
                    || value.indexOf('\n') >= 0) {
                throw bad("A header value is at most " + MAX_VALUE_LENGTH + " characters on one line");
            }
        });
        return Map.copyOf(headers);
    }

    private static OfficiumException bad(String message) {
        return OfficiumException.badRequest("telemetry_headers_invalid", message);
    }

    /** The outcome of one delivery attempt. */
    public TelemetrySettings attempted(Instant at, int status, String error, Instant advancedTo) {
        return new TelemetrySettings(projectId, endpoint, headers, advancedTo == null ? exportedUntil : advancedTo,
                at, status, error, updatedAt, updatedBy);
    }
}
