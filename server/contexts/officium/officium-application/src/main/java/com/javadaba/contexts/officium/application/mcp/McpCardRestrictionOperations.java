package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.CardRestrictionService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/** The owner's switch on a security card's restriction (card://JAVA-871). Its own class: the registry is at its size allowance. */
final class McpCardRestrictionOperations {

    private McpCardRestrictionOperations() {
    }

    static McpOperation<OfficiumCaller> setRestriction(CardRestrictionService restrictions) {
        return new McpOperation<>("cards.setRestriction",
                "Lifts (`restricted:false`) or restores (`restricted:true`) the restriction on ONE security card: until "
                        + "it is done, only the project's owner and editors read its text. Owner only (an editor gets "
                        + "`read_only`); a card of another category answers `not_restrictable`. Setting what already "
                        + "holds changes nothing. Answers `{key, restricted, visibility}`.",
                McpOperation.WRITE, "officium:write",
                McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "cardId", McpCardRef.schema(),
                        "restricted", McpSchemas.bool()), List.of("projectId", "cardId", "restricted")),
                Map.of("projectId", "11111111-1111-1111-1111-111111111111", "cardId", "JAVA-1", "restricted", false),
                (caller, params) -> restrictions.set(caller.accountId(), McpParams.uuid(params, "projectId"),
                        McpParams.requiredString(params, "cardId"), params.get("restricted").asBoolean(),
                        caller.actor()));
    }
}
