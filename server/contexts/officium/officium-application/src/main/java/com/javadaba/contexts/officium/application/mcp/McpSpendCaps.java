package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.SpendCapAdminService;
import com.javadaba.contexts.officium.application.SpendCapAnswerService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The spend cap's operations (card://JAVA-2157, decisions 5 and 6): the project setting, a card's cap override, and a
 * person's answer to a card stopped at its cap.
 */
final class McpSpendCaps {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpSpendCaps() {
    }

    static List<McpOperation<OfficiumCaller>> operations(SpendCapAdminService admin, SpendCapAnswerService answers) {
        return List.of(
                new McpOperation<>("projects.spendCaps",
                        "The project's spend caps: `enabled`, `unit` (`usd`, or `quota-share`: a percentage of "
                                + "`quotaUsd`), the `defaults` cap per card category, and `version` (0: never set, "
                                + "caps off). Any member reads it.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                        Map.of("projectId", EX_PROJECT),
                        (caller, params) -> admin.get(caller.accountId(), McpParams.uuid(params, "projectId"))),
                new McpOperation<>("projects.setSpendCaps",
                        "(Owner only) Replaces the project's spend caps. Off by default. `unit` is `usd` "
                                + "(API-equivalent dollars) or `quota-share` (percent of `quotaUsd`, required then); "
                                + "`defaults` is {<card category>: cap}. A run whose card passes its cap is stopped "
                                + "and the card asks its person. `expectedVersion` is the one projects.spendCaps "
                                + "returned.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "expectedVersion",
                                McpSchemas.integer(), "enabled", McpSchemas.bool(), "unit",
                                McpSchemas.stringEnum("usd", "quota-share"), "quotaUsd", McpSchemas.number(),
                                "defaults", McpSchemas.object()), List.of("projectId", "expectedVersion", "enabled")),
                        Map.of("projectId", EX_PROJECT, "expectedVersion", 0, "enabled", true, "unit", "usd",
                                "defaults", Map.of("feature", 25)),
                        (caller, params) -> admin.set(caller.accountId(), McpParams.uuid(params, "projectId"),
                                settings(params), McpParams.integer(params, "expectedVersion", 0), caller.actor())),
                new McpOperation<>("cards.spendCap",
                        "A card's spend cap: its own `override` and the one `inForce` (the override, else its "
                                + "category's default; null: none), in the project's `unit`.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "cardId", McpSchemas.string()),
                                List.of("projectId", "cardId")),
                        Map.of("projectId", EX_PROJECT, "cardId", "OFF-12"),
                        (caller, params) -> admin.cardCap(caller.accountId(), McpParams.uuid(params, "projectId"),
                                McpParams.requiredString(params, "cardId"))),
                new McpOperation<>("cards.setSpendCap",
                        "Sets a card's own spend cap, in the project's unit, over its category's default.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "cardId", McpSchemas.string(),
                                "amount", McpSchemas.number()), List.of("projectId", "cardId", "amount")),
                        Map.of("projectId", EX_PROJECT, "cardId", "OFF-12", "amount", 40),
                        (caller, params) -> admin.setCardCap(caller.accountId(),
                                McpParams.uuid(params, "projectId"), McpParams.requiredString(params, "cardId"),
                                params.path("amount").asDouble(0), caller.actor())),
                new McpOperation<>("cards.answerSpendCap",
                        "(A person only) Answers a card stopped at its spend cap: `raise` (with the new `cap`, above "
                                + "the spend: the card stays in Doing and the loop resumes it), `replan` (back to "
                                + "Refine, with the spend in a comment) or `reject` (with a `reason` from the closed "
                                + "rejection list). `note` is optional.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "cardId", McpSchemas.string(),
                                "answer", McpSchemas.stringEnum("raise", "replan", "reject"), "cap",
                                McpSchemas.number(), "reason", McpSchemas.string(), "note", McpSchemas.string()),
                                List.of("projectId", "cardId", "answer")),
                        Map.of("projectId", EX_PROJECT, "cardId", "OFF-12", "answer", "raise", "cap", 60),
                        (caller, params) -> answers.answer(caller.accountId(), McpParams.uuid(params, "projectId"),
                                McpParams.requiredString(params, "cardId"),
                                new SpendCapAnswerService.Answer(McpParams.requiredString(params, "answer"),
                                        params.hasNonNull("cap") ? params.path("cap").asDouble() : null,
                                        McpParams.string(params, "reason", null),
                                        McpParams.string(params, "note", null)),
                                caller.actor())));
    }

    private static SpendCapSettings settings(JsonNode params) {
        Map<String, Double> defaults = new HashMap<>();
        params.path("defaults").fields().forEachRemaining(e -> defaults.put(e.getKey(), e.getValue().asDouble()));
        return new SpendCapSettings(params.path("enabled").asBoolean(false),
                SpendCapSettings.Unit.fromWire(McpParams.string(params, "unit", "usd")),
                params.hasNonNull("quotaUsd") ? params.path("quotaUsd").asDouble() : null, defaults);
    }
}
