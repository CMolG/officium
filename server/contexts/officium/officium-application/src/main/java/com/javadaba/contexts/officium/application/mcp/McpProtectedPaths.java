package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.ProtectedPathsService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.PathHold;
import com.javadaba.contexts.officium.domain.ProtectedPaths;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The protected paths' operations (card://JAVA-2159): the project's list, a reader's report of what a card's branch
 * changed, and a person's answer to the hold that report may open.
 */
final class McpProtectedPaths {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpProtectedPaths() {
    }

    static List<McpOperation<OfficiumCaller>> operations(ProtectedPathsService service) {
        return List.of(
                new McpOperation<>("projects.protectedPaths",
                        "The project's protected paths: `enabled`, `entries` ({glob, reason, regex}: the regex is the "
                                + "glob compiled for hooks) and `version` (0: never set, no check). Any member reads it.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                        Map.of("projectId", EX_PROJECT),
                        (caller, params) -> service.get(caller.accountId(), McpParams.uuid(params, "projectId"))),
                new McpOperation<>("projects.setProtectedPaths",
                        "(Owner, a person only) Replaces the project's protected paths. Off by default. `entries` is "
                                + "[{glob, reason}]: `**/` any directories, `**` any characters, `*` and `?` within "
                                + "one path segment; no braces or negation. A card whose branch changes one is held "
                                + "until a person allows it or sends the card back. `expectedVersion` is the one "
                                + "projects.protectedPaths returned.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "expectedVersion",
                                McpSchemas.integer(), "enabled", McpSchemas.bool(), "entries",
                                McpSchemas.array(McpSchemas.object())),
                                List.of("projectId", "expectedVersion",
                                        "enabled")),
                        Map.of("projectId", EX_PROJECT, "expectedVersion", 0, "enabled", true, "entries",
                                List.of(Map.of("glob", "ops/prod/**", "reason", "Production scripts"))),
                        (caller, params) -> service.set(caller.accountId(), McpParams.uuid(params, "projectId"),
                                params.path("enabled").asBoolean(false), entries(params.path("entries")),
                                McpParams.integer(params, "expectedVersion", 0), caller.actor())),
                new McpOperation<>("cards.reportChangedPaths",
                        "Reports the repository-relative `paths` a card's branch changed (`git diff --name-only`), at "
                                + "`head`. The server matches them against the project's protected paths and answers "
                                + "`held`: a held card waits on a person (it opens a request) and is not integrated. "
                                + "`truncated` true when the list could not be read in full, which holds the card.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "key", McpSchemas.string(),
                                "paths", McpSchemas.array(McpSchemas.string()), "head", McpSchemas.string(),
                                "truncated", McpSchemas.bool()), List.of("projectId", "key", "paths")),
                        Map.of("projectId", EX_PROJECT, "key", "OFF-12", "paths", List.of("ops/prod/deploy.sh"),
                                "head", "abc1234"),
                        (caller, params) -> service.report(caller.accountId(), McpParams.uuid(params, "projectId"),
                                McpParams.requiredString(params, "key"), McpParams.stringArray(params, "paths"),
                                params.path("truncated").asBoolean(false), PathHold.Source.INTEGRATE,
                                McpParams.string(params, "head", null), caller.actor())),
                new McpOperation<>("cards.answerProtectedPaths",
                        "(A person only) Answers a card held for changing protected paths: `allow` (those paths, on "
                                + "this card) or `sendBack` (to To do, with findings naming each path). `note` is "
                                + "optional.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "key", McpSchemas.string(),
                                "answer", McpSchemas.stringEnum("allow", "sendBack"), "note", McpSchemas.string()),
                                List.of("projectId", "key", "answer")),
                        Map.of("projectId", EX_PROJECT, "key", "OFF-12", "answer", "allow"),
                        (caller, params) -> service.answer(caller.accountId(), McpParams.uuid(params, "projectId"),
                                McpParams.requiredString(params, "key"), McpParams.requiredString(params, "answer"),
                                McpParams.string(params, "note", null), caller.actor())));
    }

    private static List<ProtectedPaths.Input> entries(JsonNode node) {
        List<ProtectedPaths.Input> entries = new ArrayList<>();
        node.forEach(entry -> entries.add(new ProtectedPaths.Input(entry.path("glob").asText(null),
                entry.path("reason").asText(null))));
        return entries;
    }
}
