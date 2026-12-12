package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.AgentWorkService;
import com.javadaba.contexts.officium.application.CardService;
import com.javadaba.contexts.officium.application.CardTimeService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/** {@code cards.logTime} and {@code cards.delete}, out of {@link OfficiumMcpRegistry}, which is at its size allowance. */
final class McpCardRecords {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";
    private static final String EX_CARD = "22222222-2222-2222-2222-222222222222";
    private static final String WRITE = McpOperation.WRITE;
    private static final String SCOPE_WRITE = "officium:write";

    private McpCardRecords() {
    }

    static List<McpOperation<OfficiumCaller>> operations(CardService cards, CardTimeService time,
            AgentWorkService agentWork) {
        return List.of(
                new McpOperation<>("cards.logTime", "Logs hours against a card for a given date.", WRITE, SCOPE_WRITE,
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "cardId", McpCardRef.schema(),
                                "date",
                                McpSchemas.string(), "hours", McpSchemas.number(), "who", McpSchemas.string(), "note",
                                McpSchemas.string()), List.of("projectId", "cardId", "date", "hours")),
                        Map.of("projectId", EX_PROJECT, "cardId", "OFF-12", "date", "2026-09-14", "hours", 2.5),
                        (caller, params) -> {
                            var entry = time.add(caller.accountId(), McpParams.uuid(params, "projectId"),
                                    McpParams.requiredString(params, "cardId"),
                                    java.time.LocalDate.parse(McpParams.requiredString(params, "date")),
                                    McpParams.number(params, "hours", 0.0), McpParams.string(params, "who", null),
                                    McpParams.string(params, "note", null), caller.actor());
                            agentWork.continues(McpParams.uuid(params, "projectId"), entry.cardId(), caller.actor());
                            return entry;
                        }),

                new McpOperation<>("cards.delete", "Soft-deletes a card.", WRITE, SCOPE_WRITE,
                        McpSchemas.schema(
                                Map.of("projectId", McpSchemas.string(), "cardId", McpCardRef.schema(),
                                        "expectedVersion",
                                        McpSchemas.integer()),
                                List.of("projectId", "cardId", "expectedVersion")),
                        Map.of("projectId", EX_PROJECT, "cardId", EX_CARD, "expectedVersion", 1),
                        (caller, params) -> {
                            cards.delete(caller.accountId(), McpParams.uuid(params, "projectId"),
                                    McpCardRef.id(cards, caller, params),
                                    McpParams.integer(params, "expectedVersion", 0), caller.actor());
                            return Map.of("deleted", true);
                        }));
    }
}
