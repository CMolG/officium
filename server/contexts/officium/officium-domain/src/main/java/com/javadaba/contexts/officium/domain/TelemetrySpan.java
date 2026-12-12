package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Map;

/**
 * One span of an exported card trace (card://JAVA-2160). {@code attributes} values are a String, Long, Double,
 * Boolean or a List of Strings, and every key is in {@link TelemetryAttributes#ALLOWED}.
 */
public record TelemetrySpan(String traceId, String spanId, String parentSpanId, String name, Instant start,
        Instant end, Map<String, Object> attributes) {

    public TelemetrySpan {
        attributes = Map.copyOf(attributes);
        for (String key : attributes.keySet()) {
            if (!TelemetryAttributes.ALLOWED.contains(key)) {
                throw new IllegalArgumentException("Attribute not on the telemetry allowlist: " + key);
            }
        }
    }
}
