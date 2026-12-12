package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.SystemaService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/**
 * The Run sweep button's operations (card://JAVA-1615): ask for a sweep of an open control branch, read the requests
 * with who could run them, and let a window that cannot run one say so. The service is reached through
 * {@link SystemaService#sweeps()} inside each handler, so the registry test can build the table with no service.
 */
final class McpSystemaSweeps {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpSystemaSweeps() {
    }

    static List<McpOperation<OfficiumCaller>> operations(SystemaService systema) {
        return List.of(
                op("systema.sweepRequests.request", "Asks for a sweep of an OPEN control branch. One request per "
                        + "branch is pending at a time: a second ask returns it. Refused with `nobody_online` "
                        + "(409, the body names the command to run by hand) when no autoloop or agent window can run it.",
                        Map.of("branch", McpSchemas.string()), List.of("projectId", "branch"), McpOperation.WRITE,
                        "officium:write", Map.of("branch", "control/sprint-1"),
                        (c, p) -> systema.sweeps().request(c.accountId(), McpParams.uuid(p, "projectId"),
                                McpParams.requiredString(p, "branch"), c.actor())),
                op("systema.sweepRequests.list", "The latest sweep request of every branch (queued, running, done "
                        + "or failed) and who could run one now: the autoloop branches, the waiting windows and the "
                        + "command to run by hand.", Map.of(), List.of("projectId"), McpOperation.READ,
                        "officium:read", Map.of(),
                        (c, p) -> systema.sweeps().list(c.accountId(), McpParams.uuid(p, "projectId"))),
                op("systema.sweepRequests.fail", "A runner that cannot run the sweep ends its request with the reason "
                        + "(at most 500 characters).",
                        Map.of("requestId", McpSchemas.string(), "reason", McpSchemas.string()),
                        List.of("projectId", "requestId", "reason"), McpOperation.WRITE, "officium:write",
                        Map.of("requestId", "33333333-3333-3333-3333-333333333333", "reason", "branch not in checkout"),
                        (c, p) -> Map.of("failed", systema.sweeps().fail(c.accountId(), McpParams.uuid(p, "projectId"),
                                McpParams.uuid(p, "requestId"), McpParams.requiredString(p, "reason")))));
    }

    private static McpOperation<OfficiumCaller> op(String key, String summary, Map<String, Object> extra,
            List<String> required, String mode, String scope, Map<String, Object> example,
            McpOperation.Handler<OfficiumCaller> handler) {
        Map<String, Object> properties = new java.util.LinkedHashMap<>(Map.of("projectId", McpSchemas.string()));
        properties.putAll(extra);
        Map<String, Object> ex = new java.util.LinkedHashMap<>(Map.of("projectId", EX_PROJECT));
        ex.putAll(example);
        return new McpOperation<>(key, summary, mode, scope, McpSchemas.schema(properties, required), ex, handler);
    }
}
