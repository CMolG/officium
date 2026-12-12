package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.SystemaGate;
import com.javadaba.contexts.officium.domain.SystemaGate.ModuleCoverage;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** JSON in and out of the advisory gate (card://JAVA-1604): the coverage-report artifact in, the stored gate out. */
final class SystemaGates {

    private SystemaGates() {
    }

    /** Reads what the gate needs of a {@code coverage-report}: per-module percentages, ratchet finding ids, red suites. */
    static SystemaGate.Report report(ObjectMapper mapper, String content) {
        JsonNode root;
        try {
            root = mapper.readTree(content);
        } catch (JsonProcessingException e) {
            return null;
        }
        Map<String, ModuleCoverage> modules = new LinkedHashMap<>();
        for (JsonNode m : root.path("modules")) {
            boolean measured = m.path("measured").asBoolean();
            JsonNode mutation = m.path("mutation");
            boolean mutated = mutation.path("measured").asBoolean();
            modules.put(m.path("path").asText(),
                    new ModuleCoverage(measured ? percent(m.path("lines")) : null,
                            measured ? percent(m.path("branches")) : null,
                            mutated ? mutation.path("score").asDouble() : null,
                            mutated && mutation.path("baseline").hasNonNull("score")
                                    ? mutation.path("baseline").path("score").asDouble()
                                    : null,
                            mutated ? newSurvivors(mutation.path("survivors")) : 0,
                            union(m)));
        }
        Set<String> ratchet = new HashSet<>();
        Set<String> blocks = new HashSet<>();
        Set<String> functions = new HashSet<>();
        for (JsonNode f : root.path("findings")) {
            switch (f.path("kind").asText()) {
                case "ratchet" -> ratchet.add(f.path("id").asText());
                case "duplicated-block" -> blocks.add(f.path("id").asText());
                case "complex-function" -> functions.add(f.path("id").asText());
                default -> {
                }
            }
        }
        Set<String> instruments = new HashSet<>();
        root.path("instruments").fields().forEachRemaining(e -> {
            if (e.getValue().path("measured").asBoolean()) {
                instruments.add(e.getKey());
            }
        });
        return new SystemaGate.Report(modules, ratchet, root.path("redSuites").asInt(), blocks, functions, instruments);
    }

    /** The combined figure only when it is a union of both sides; a one-sided one is the unit figure again, never set against a union (JAVA-2730). */
    private static Double union(JsonNode module) {
        return "both".equals(module.path("combinedSource").asText())
                ? percent(module.path("combined").path("lines"))
                : null;
    }

    private static int newSurvivors(JsonNode survivors) {
        int count = 0;
        for (JsonNode s : survivors) {
            if (s.path("new").asBoolean()) {
                count++;
            }
        }
        return count;
    }

    /** A module with no lines (or no branches) has no percentage: not measured, never 0. */
    private static Double percent(JsonNode counts) {
        long total = counts.path("total").asLong();
        return total == 0 ? null : 100.0 * counts.path("covered").asLong() / total;
    }

    static String write(ObjectMapper mapper, SystemaGate.Result result) {
        return json(mapper, result);
    }

    static String writeModules(ObjectMapper mapper, List<String> modules) {
        return json(mapper, modules == null ? List.of() : modules);
    }

    static SystemaGate.Result read(ObjectMapper mapper, String json) {
        try {
            return json == null ? null : mapper.readValue(json, SystemaGate.Result.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    static List<String> readModules(ObjectMapper mapper, String json) {
        try {
            return json == null
                    ? List.of()
                    : mapper.readValue(json, mapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private static String json(ObjectMapper mapper, Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write the gate", e);
        }
    }
}
