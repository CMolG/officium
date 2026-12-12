package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.HoldoutCheckService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code cards.setHoldoutChecks} (card://JAVA-2156): replaces a card's holdout checks. There is no read operation of its
 * own: {@code cards.get} carries them to whoever may see them, and to no agent that works the card in to do or doing.
 */
final class McpHoldoutChecks {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpHoldoutChecks() {
    }

    static List<McpOperation<OfficiumCaller>> operations(HoldoutCheckService service) {
        Map<String, Object> check = McpSchemas.objectOf(Map.of("kind", McpSchemas.stringEnum("scenario", "command"),
                "text", McpSchemas.string()), List.of("kind", "text"));
        return List.of(new McpOperation<>("cards.setHoldoutChecks",
                "Replaces the card's holdout checks: acceptance scenarios (`kind` `scenario`) or commands (`kind` "
                        + "`command`) the implementer is never shown, labeled H1..Hn by order, at most 20 of 2,000 "
                        + "characters. The reviewer answers each label at Review. Needs the project's holdout checks "
                        + "turned on (`holdout_checks_disabled` otherwise). An agent writes them only in refine "
                        + "(`holdout_checks_agent_refine_only`); a person at any status. `checks: []` removes them all.",
                McpOperation.WRITE, "officium:write",
                McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "cardId", McpSchemas.string(), "checks",
                        McpSchemas.array(check)), List.of("projectId", "cardId", "checks")),
                Map.of("projectId", EX_PROJECT, "cardId", "OFF-12", "checks", List.of()),
                (caller, params) -> service.replace(caller.accountId(), McpParams.uuid(params, "projectId"),
                        McpParams.requiredString(params, "cardId"), drafts(params.path("checks")), caller.actor())));
    }

    private static List<HoldoutCheckService.Draft> drafts(JsonNode checks) {
        List<HoldoutCheckService.Draft> drafts = new ArrayList<>();
        checks.forEach(node -> drafts.add(
                new HoldoutCheckService.Draft(node.path("kind").asText(""), node.path("text").asText(null))));
        return drafts;
    }
}
