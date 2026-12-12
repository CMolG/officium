package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.TelemetrySettingsService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a project exports its agent runs as OpenTelemetry traces (card://JAVA-2160): owner only, the collector's
 * header values are never returned.
 */
final class McpTelemetry {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";
    private static final Map<String, Object> PROJECT = Map.of("projectId", McpSchemas.string());

    private McpTelemetry() {
    }

    static List<McpOperation<OfficiumCaller>> operations(TelemetrySettingsService telemetry) {
        return List.of(
                new McpOperation<>("projects.telemetry",
                        "(Owner only) Where the project exports its runs as OpenTelemetry traces: `enabled`, the "
                                + "`endpoint`, the `headerNames` (values are never returned), `exportedUntil` and the "
                                + "last delivery's `lastStatus` and `lastError`. Off by default.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(PROJECT, List.of("projectId")), Map.of("projectId", EX_PROJECT),
                        (caller, params) -> telemetry.get(caller.accountId(), McpParams.uuid(params, "projectId"))),
                new McpOperation<>("projects.setTelemetry",
                        "(Owner only) Turns on trace export to an OTLP/HTTP collector: `endpoint` is the full "
                                + "`.../v1/traces` URL (https, a public address). `headers` are sent with each "
                                + "delivery (collector credentials, stored encrypted); omit them to keep the stored "
                                + "ones, `{}` clears them. Only run facts leave: never titles, descriptions, plans, "
                                + "comments, people or machines.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "endpoint", McpSchemas.string(),
                                "headers", McpSchemas.object()), List.of("projectId", "endpoint")),
                        Map.of("projectId", EX_PROJECT, "endpoint", "https://otel.example.com/v1/traces"),
                        (caller, params) -> telemetry.set(caller.accountId(), McpParams.uuid(params, "projectId"),
                                McpParams.requiredString(params, "endpoint"), headers(params))),
                new McpOperation<>("projects.deleteTelemetry",
                        "(Owner only) Turns trace export off and forgets the endpoint and its headers.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(PROJECT, List.of("projectId")), Map.of("projectId", EX_PROJECT),
                        (caller, params) -> {
                            telemetry.delete(caller.accountId(), McpParams.uuid(params, "projectId"));
                            return Map.of("enabled", false);
                        }),
                new McpOperation<>("projects.testTelemetry",
                        "(Owner only) Posts an empty batch to the configured collector and returns its `status` "
                                + "and `error`. Moves nothing.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(PROJECT, List.of("projectId")), Map.of("projectId", EX_PROJECT),
                        (caller, params) -> telemetry.test(caller.accountId(),
                                McpParams.uuid(params, "projectId"))));
    }

    /** Null when the call did not carry {@code headers}: the stored ones stay. */
    private static Map<String, String> headers(JsonNode params) {
        if (!params.has("headers")) {
            return null;
        }
        Map<String, String> headers = new HashMap<>();
        params.path("headers").fields().forEachRemaining(e -> headers.put(e.getKey(), e.getValue().asText()));
        return headers;
    }
}
