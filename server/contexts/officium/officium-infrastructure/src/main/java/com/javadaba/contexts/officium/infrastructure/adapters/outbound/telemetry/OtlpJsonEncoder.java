package com.javadaba.contexts.officium.infrastructure.adapters.outbound.telemetry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.javadaba.contexts.officium.domain.TelemetryAttributes;
import com.javadaba.contexts.officium.domain.TelemetrySpan;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * An OTLP/HTTP JSON {@code ExportTraceServiceRequest} (card://JAVA-2160, decision 1): hex ids, unix-nano times as
 * strings, int64 as strings, enums as integers. Written by hand so no OpenTelemetry library enters the build.
 */
final class OtlpJsonEncoder {

    private static final int SPAN_KIND_INTERNAL = 1;

    private final ObjectMapper mapper;

    OtlpJsonEncoder(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    String encode(UUID projectId, List<TelemetrySpan> spans) {
        ObjectNode request = mapper.createObjectNode();
        ObjectNode resourceSpans = request.putArray("resourceSpans").addObject();
        ArrayNode resource = resourceSpans.putObject("resource").putArray("attributes");
        resource.add(attribute("service.name", "officium"));
        resource.add(attribute(TelemetryAttributes.PROJECT_ID, projectId.toString()));
        ObjectNode scope = resourceSpans.putArray("scopeSpans").addObject();
        scope.putObject("scope").put("name", "officium");
        ArrayNode out = scope.putArray("spans");
        spans.forEach(span -> out.add(span(span)));
        return request.toString();
    }

    private ObjectNode span(TelemetrySpan span) {
        ObjectNode node = mapper.createObjectNode();
        node.put("traceId", span.traceId());
        node.put("spanId", span.spanId());
        if (span.parentSpanId() != null) {
            node.put("parentSpanId", span.parentSpanId());
        }
        node.put("name", span.name());
        node.put("kind", SPAN_KIND_INTERNAL);
        node.put("startTimeUnixNano", nanos(span.start()));
        node.put("endTimeUnixNano", nanos(span.end()));
        ArrayNode attributes = node.putArray("attributes");
        span.attributes().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> attributes.add(attribute(e.getKey(), e.getValue())));
        return node;
    }

    private static String nanos(Instant at) {
        return Long.toString(at.getEpochSecond() * 1_000_000_000L + at.getNano());
    }

    private ObjectNode attribute(String key, Object value) {
        ObjectNode node = mapper.createObjectNode();
        node.put("key", key);
        node.set("value", any(value));
        return node;
    }

    private ObjectNode any(Object value) {
        ObjectNode node = mapper.createObjectNode();
        switch (value) {
            case Boolean b -> node.put("boolValue", b);
            case Long l -> node.put("intValue", Long.toString(l));
            case Integer i -> node.put("intValue", Integer.toString(i));
            case Double d -> node.put("doubleValue", d);
            case List<?> list -> {
                ArrayNode values = node.putObject("arrayValue").putArray("values");
                list.forEach(item -> values.add(any(item)));
            }
            default -> node.put("stringValue", value.toString());
        }
        return node;
    }
}
