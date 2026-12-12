package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.javadaba.contexts.officium.domain.routing.Hysteresis;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile;
import com.javadaba.contexts.officium.domain.routing.RoutingProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * A routing lockfile as the JSON document the spec shows (card://JAVA-2608), written and read field by field: no
 * reflection, so it needs no registration for a native build (invariant 8).
 */
final class RoutingLockfileJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private RoutingLockfileJson() {
    }

    static String write(RoutingLockfile lock) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("profile", lock.profile().wire());
        root.put("version", lock.version().toString());
        root.put("parent_version", lock.parentVersion() == null ? null : lock.parentVersion().toString());
        root.put("anchor_ref", lock.anchorRef());
        root.put("matrix_hash", lock.matrixHash());
        root.put("policy_hash", lock.policyHash());
        root.put("status", lock.status().name().toLowerCase(Locale.ROOT));
        root.put("promotable", lock.promotable());
        ObjectNode cells = root.putObject("cells");
        lock.cells().forEach((key, cell) -> {
            ObjectNode c = cells.putObject(key);
            c.put("primary", cell.primary());
            ArrayNode fallbacks = c.putArray("fallbacks");
            cell.fallbacks().forEach(fallbacks::add);
            ObjectNode deltas = c.putObject("expected_deltas_vs_anchor");
            deltas.put("cost_reduction", cell.costReduction());
            deltas.put("quality_retention", cell.qualityRetention());
            if (cell.blockedBecause() != null) {
                c.put("blocked", cell.blockedBecause());
            }
        });
        return root.toString();
    }

    static RoutingLockfile read(String json) {
        JsonNode root = tree(json);
        Map<String, RoutingLockfile.Cell> cells = new TreeMap<>();
        root.get("cells").fields().forEachRemaining(e -> {
            JsonNode c = e.getValue();
            List<String> fallbacks = new ArrayList<>();
            c.path("fallbacks").forEach(f -> fallbacks.add(f.asText()));
            JsonNode deltas = c.path("expected_deltas_vs_anchor");
            cells.put(e.getKey(),
                    new RoutingLockfile.Cell(text(c, "primary"), fallbacks, number(deltas, "cost_reduction"),
                            number(deltas, "quality_retention"), text(c, "blocked")));
        });
        return new RoutingLockfile(RoutingProfile.fromWire(root.get("profile").asText()),
                RoutingLockfile.SemVer.parse(root.get("version").asText()),
                text(root, "parent_version") == null
                        ? null
                        : RoutingLockfile.SemVer.parse(text(root, "parent_version")),
                text(root, "anchor_ref"), text(root, "matrix_hash"), text(root, "policy_hash"),
                RoutingLockfile.Status.valueOf(root.get("status").asText().toUpperCase(Locale.ROOT)), cells,
                root.path("promotable").asBoolean(false));
    }

    static String writeStates(Map<String, Hysteresis.State> states) {
        ObjectNode root = MAPPER.createObjectNode();
        states.forEach(
                (cell, s) -> root.putObject(cell).put("incumbent", s.incumbent()).put("challenger", s.challenger())
                        .put("streak", s.streak()));
        return root.toString();
    }

    static Map<String, Hysteresis.State> readStates(String json) {
        Map<String, Hysteresis.State> states = new TreeMap<>();
        if (json == null) {
            return states;
        }
        tree(json).fields().forEachRemaining(e -> states.put(e.getKey(), new Hysteresis.State(
                text(e.getValue(), "incumbent"), text(e.getValue(), "challenger"),
                e.getValue().path("streak").asInt())));
        return states;
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static Double number(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asDouble();
    }

    private static JsonNode tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("A stored routing lockfile is not valid JSON", ex);
        }
    }
}
