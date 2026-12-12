package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.SharedWork;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/** The two reads of what agents are working on right now, as the caller may see who. */
final class McpWorking {

    private static final String SCOPE_READ = "officium:read";

    private McpWorking() {
    }

    static List<McpOperation<OfficiumCaller>> operations(SharedWork work) {
        return List.of(new McpOperation<>("cards.working",
                "The cards an agent is actively working on right now in this project, each with its live "
                        + "status lines (newest first). Check it before picking a card, so two agents don't work "
                        + "the same one.",
                McpOperation.READ, SCOPE_READ,
                McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                Map.of("projectId", "00000000-0000-0000-0000-000000000000"),
                (caller, params) -> work.active(caller.accountId(), McpParams.uuid(params, "projectId"))),
                new McpOperation<>("cards.workingEverywhere",
                        "cards.working over every project you can see, grouped by project: each project with at least "
                                + "one card an agent is working on right now, and each of those cards with its session "
                                + "(latest status first). Projects with nothing running are left out.",
                        McpOperation.READ, SCOPE_READ,
                        McpSchemas.schema(Map.of(), List.of()),
                        Map.of(),
                        (caller, params) -> work.activeEverywhere(caller.accountId())));
    }
}
