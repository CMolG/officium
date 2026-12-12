package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.WakeReasonSettings;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.WakeReasons;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;
import com.javadaba.platform.mcp.McpToolException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The project's wake reasons (JAVA-1831): {@code projects.wakeReasons} and {@code projects.setWakeReasons}. */
final class McpWakeReasons {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpWakeReasons() {
    }

    static List<McpOperation<OfficiumCaller>> operations(WakeReasonSettings wakes) {
        return List.of(
                new McpOperation<>("projects.wakeReasons",
                        "The project's closed list of wake reasons: why a card may wake a person. With a list set, "
                                + "an agent's `human` card (cards.requestHuman, cards.create, cards.setExecutor "
                                + "to human) must name one, by its `reason` argument (an id or a name) or a "
                                + "description line `Wakes a person: <reason>`, and is refused otherwise. Each "
                                + "reason has `id`, `name`, `hint` and `openCards` (open human cards naming it); "
                                + "`unnamed` is the keys of open human cards that name none. An empty list is off. "
                                + "`version` is what projects.setWakeReasons expects (0: never set). Any member "
                                + "reads it.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                        Map.of("projectId", EX_PROJECT),
                        (caller, params) -> wakes.get(caller.accountId(), McpParams.uuid(params, "projectId"))),
                new McpOperation<>("projects.setWakeReasons",
                        "(Owner only) Replaces the project's wake reasons, in order: `reasons` is a list of {id "
                                + "(lowercase letters, digits, hyphens), name (up to 60), hint (up to 300)}, at "
                                + "most 20; an empty list turns the check off. A reason an open human card still "
                                + "names cannot be removed (`wake_reason_in_use`). `expectedVersion` is the one "
                                + "projects.wakeReasons returned (`version_conflict` otherwise).",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "expectedVersion",
                                McpSchemas.integer(), "reasons", McpSchemas.array(McpSchemas.object())),
                                List.of("projectId", "expectedVersion", "reasons")),
                        Map.of("projectId", EX_PROJECT, "expectedVersion", 0, "reasons",
                                List.of(Map.of("id", "decision", "name", "A decision only a person can make",
                                        "hint", "Product direction, spend, naming"))),
                        (caller, params) -> wakes.set(caller.accountId(), McpParams.uuid(params, "projectId"),
                                reasons(params.path("reasons")), McpParams.integer(params, "expectedVersion", 0),
                                caller.actor())));
    }

    /** The wire list as a tree, so a native build needs no reflective deserialization. */
    static List<WakeReasons.Reason> reasons(JsonNode node) {
        if (!node.isArray()) {
            throw McpToolException.invalid("reasons must be an array", "/reasons");
        }
        List<WakeReasons.Reason> list = new ArrayList<>();
        for (JsonNode item : node) {
            list.add(new WakeReasons.Reason(text(item, "id"), text(item, "name"), text(item, "hint")));
        }
        return list;
    }

    private static String text(JsonNode item, String field) {
        return item.hasNonNull(field) ? item.get(field).asText() : null;
    }
}
