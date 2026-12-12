package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpToolException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * card://JAVA-2602: the project a call that names none is about. 998 of 2,822 MCP refusals in Nov 16-22 lacked a
 * {@code projectId} that the call itself made plain: a card key whose prefix only one of the caller's projects has, or
 * a machine that leases work in only one project. JAVA-2189's default (the account's only active project) never fired
 * for an account with several.
 *
 * <p>Sources, strongest first: the card key the call names ({@code key}, {@code keyOrId}, {@code cardId},
 * {@code card}; {@code PROJ-12} and an epic's {@code PROJ-12@review}), matched against the key prefixes of the projects
 * the caller can access; the projects in which the calling {@code machine} holds a live lease; and the caller's only
 * active project. A value is answered only when it is certain: several matching projects, or a key and a lease that
 * point at different ones, refuse the call with {@code invalid_params} listing the candidates, never a guess.
 */
public final class ProjectInference {

    /** A project the caller can access, as inference reads it. */
    public record Candidate(UUID id, String keyPrefix, String name) {
    }

    private static final Pattern KEY = Pattern.compile("^([A-Za-z][A-Za-z0-9]{1,9})-\\d+(@review)?$");
    private static final List<String> KEY_PARAMS = List.of("key", "keyOrId", "cardId", "card");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    static final String OMITTED = "May be omitted: Officium then infers it from the card key the call names (its "
            + "prefix belongs to one project you can access), else from the projects your `machine` leases work "
            + "in, else from your only active project. If that points at several projects, the call is refused "
            + "with the candidates; send the id then.";

    private ProjectInference() {
    }

    /**
     * The id to fill in, or null when nothing names one. Throws {@code invalid_params} when the call's own params
     * point at several projects or contradict each other.
     */
    public static JsonNode infer(JsonNode params, List<Candidate> accessible, BiPredicate<UUID, String> leases) {
        String prefix = keyPrefix(params);
        String machine = text(params, "machine");
        List<Candidate> byKey = prefix == null
                ? List.of()
                : accessible.stream().filter(c -> prefix.equalsIgnoreCase(c.keyPrefix())).toList();
        List<Candidate> byLease = machine == null
                ? List.of()
                : accessible.stream().filter(c -> leases.test(c.id(), machine)).toList();
        if (!byKey.isEmpty()) {
            if (byKey.size() == 1) {
                Candidate only = byKey.getFirst();
                if (!byLease.isEmpty() && byLease.stream().noneMatch(c -> c.id().equals(only.id()))) {
                    throw refused("The card key names project " + only.keyPrefix() + " but machine " + machine
                            + " leases work only in another project", List.of(only, byLease.getFirst()));
                }
                return id(only);
            }
            List<Candidate> narrowed = byKey.stream().filter(byLease::contains).toList();
            if (narrowed.size() == 1) {
                return id(narrowed.getFirst());
            }
            throw refused("Several of your projects use the key prefix " + prefix.toUpperCase(Locale.ROOT), byKey);
        }
        if (!byLease.isEmpty()) {
            if (byLease.size() == 1) {
                return id(byLease.getFirst());
            }
            throw refused("Machine " + machine + " leases work in several projects", byLease);
        }
        return accessible.size() == 1 ? id(accessible.getFirst()) : null;
    }

    /** {@code op} with its {@code projectId} documented as omissible, when it declares one; else {@code op}. */
    @SuppressWarnings("unchecked")
    public static <C> McpOperation<C> documented(McpOperation<C> op) {
        Object properties = op.inputSchema().get("properties");
        if (!(properties instanceof Map<?, ?> props) || !(props.get("projectId") instanceof Map<?, ?> projectId)) {
            return op;
        }
        Map<String, Object> described = new LinkedHashMap<>((Map<String, Object>) projectId);
        described.put("description", OMITTED);
        Map<String, Object> newProps = new LinkedHashMap<>((Map<String, Object>) props);
        newProps.put("projectId", described);
        Map<String, Object> schema = new LinkedHashMap<>(op.inputSchema());
        schema.put("properties", newProps);
        return new McpOperation<>(op.key(), op.summary(), op.mode(), op.scope(), schema, op.example(), op.handler());
    }

    static String keyPrefix(JsonNode params) {
        for (String name : KEY_PARAMS) {
            String value = text(params, name);
            if (value != null) {
                Matcher key = KEY.matcher(value);
                if (key.matches()) {
                    return key.group(1);
                }
            }
        }
        return null;
    }

    private static String text(JsonNode params, String name) {
        JsonNode value = params == null ? null : params.get(name);
        return value != null && value.isTextual() && !value.asText().isBlank() ? value.asText().strip() : null;
    }

    private static JsonNode id(Candidate candidate) {
        return TextNode.valueOf(candidate.id().toString());
    }

    private static McpToolException refused(String why, List<Candidate> candidates) {
        ArrayNode listed = MAPPER.createArrayNode();
        candidates.stream().distinct().forEach(c -> listed.addObject().put("projectId", c.id().toString())
                .put("keyPrefix", c.keyPrefix()).put("name", c.name()));
        return new McpToolException("invalid_params", why + ": send projectId explicitly (candidates in `current`).",
                "/params/projectId", listed);
    }
}
