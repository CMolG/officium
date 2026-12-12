package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.TermService;
import com.javadaba.contexts.officium.application.TermView;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.Term;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;
import com.javadaba.platform.mcp.McpToolException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The project's term store (JAVA-1830): {@code terms.list}, {@code terms.upsert} and {@code terms.delete}. */
final class McpTerms {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpTerms() {
    }

    static List<McpOperation<OfficiumCaller>> operations(TermService terms) {
        return List.of(
                new McpOperation<>("terms.list",
                        "The project's term store: the names the writing checker holds each concept to. Each term "
                                + "has `canonical` (the name to use), `synonyms` (names that must give way to it), "
                                + "`kind` (noun or verb), `category` (product, package, role, mod, step, route, "
                                + "command, concept), `note`, `owner`, `source` (generated or manual) and `version`. "
                                + "Any member reads it.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                        Map.of("projectId", EX_PROJECT),
                        (caller, params) -> TermView
                                .list(terms.list(caller.accountId(), McpParams.uuid(params, "projectId")))),
                new McpOperation<>("terms.upsert",
                        "(Editor or owner) Creates or updates up to 500 terms in one call, matched by `canonical`, "
                                + "ignoring case. `canonical` is up to 80 characters, `synonyms` at most 20 of up to "
                                + "80, `note` up to 300; a project holds at most 2,000 terms. A synonym another term "
                                + "already holds refuses the whole call (`term_synonym_taken`, naming both terms). "
                                + "Send `expectedVersion` on an entry to make it a guarded edit (`version_conflict` "
                                + "otherwise). The answer is {created, updated, unchanged, terms}.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "terms",
                                McpSchemas.array(McpSchemas.object())), List.of("projectId", "terms")),
                        Map.of("projectId", EX_PROJECT, "terms", List.of(Map.of("canonical", "card", "kind", "noun",
                                "category", "concept", "synonyms", List.of("ticket", "task"), "note",
                                "The unit of work on the board"))),
                        (caller, params) -> TermView.result(terms.upsert(caller.accountId(),
                                McpParams.uuid(params, "projectId"), entries(params.path("terms")),
                                caller.actor()))),
                new McpOperation<>("terms.delete",
                        "(Editor or owner) Deletes one term by `canonical`, ignoring case (`term_not_found` when "
                                + "there is none).",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "canonical",
                                McpSchemas.string()), List.of("projectId", "canonical")),
                        Map.of("projectId", EX_PROJECT, "canonical", "ticket"),
                        (caller, params) -> {
                            terms.delete(caller.accountId(), McpParams.uuid(params, "projectId"),
                                    McpParams.requiredString(params, "canonical"), caller.actor());
                            return Map.of("deleted", true);
                        }));
    }

    /** The wire list as a tree, so a native build needs no reflective deserialization. */
    static List<Term.Entry> entries(JsonNode node) {
        if (!node.isArray()) {
            throw McpToolException.invalid("terms must be an array", "/terms");
        }
        List<Term.Entry> entries = new ArrayList<>();
        for (JsonNode item : node) {
            List<String> synonyms = new ArrayList<>();
            item.path("synonyms").forEach(synonym -> synonyms.add(synonym.asText()));
            entries.add(new Term.Entry(text(item, "canonical"), text(item, "kind"), text(item, "category"), synonyms,
                    text(item, "note"), text(item, "owner"), text(item, "source"),
                    item.hasNonNull("expectedVersion") ? item.get("expectedVersion").asInt() : null));
        }
        return entries;
    }

    private static String text(JsonNode item, String field) {
        return item.hasNonNull(field) ? item.get(field).asText() : null;
    }
}
