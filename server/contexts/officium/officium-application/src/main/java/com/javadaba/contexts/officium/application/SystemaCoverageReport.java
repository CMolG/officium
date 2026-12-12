package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.OfficiumException;

import java.util.Set;

/** Shape check of the {@code coverage-report} artifact (version 1), JAVA-1604: counts are non-negative and covered never exceeds total. */
final class SystemaCoverageReport {

    static final String KIND = "coverage-report";
    static final int MAX_FINDINGS = 5000;

    private SystemaCoverageReport() {
    }

    static void validate(ObjectMapper mapper, String content) {
        JsonNode root;
        try {
            root = mapper.readTree(content == null ? "" : content);
        } catch (JsonProcessingException e) {
            throw invalid("it is not JSON");
        }
        if (root == null || root.path("version").asInt() != 1 || !root.path("modules").isArray()) {
            throw invalid("it needs version 1 and a modules array");
        }
        for (JsonNode module : root.get("modules")) {
            if (!module.path("path").isTextual() || !module.path("measured").isBoolean()) {
                throw invalid("a module needs a path and a measured flag");
            }
            if (module.get("measured").asBoolean()) {
                counts(module.path("lines"), module.path("path").asText());
                counts(module.path("branches"), module.path("path").asText());
            }
            for (String side : new String[]{"e2e", "combined"}) {
                if (module.has(side)) {
                    counts(module.get(side).path("lines"), module.path("path").asText() + " " + side);
                }
            }
            if (module.has("combinedSource") && (!module.has("combined")
                    || !Set.of("both", "unit", "e2e").contains(module.get("combinedSource").asText()))) {
                throw invalid("module " + module.path("path").asText()
                        + " has a combinedSource that is not both, unit or e2e, or no combined figure");
            }
            if (module.has("mutation")) {
                mutation(module.get("mutation"), module.path("path").asText());
            }
            if (module.has("duplication")) {
                duplication(module.get("duplication"), module.path("path").asText());
            }
        }
        quality(root);
    }

    /** The optional per-module mutation figures (JAVA-1611): a measured one has a 0 to 100 score and a survivors array. */
    private static void mutation(JsonNode node, String path) {
        if (!node.path("measured").isBoolean()) {
            throw invalid("module " + path + " has a mutation without a measured flag");
        }
        if (!node.get("measured").asBoolean()) {
            return;
        }
        JsonNode score = node.path("score");
        if (!score.isNumber() || score.asDouble() < 0 || score.asDouble() > 100 || !node.path("survivors").isArray()) {
            throw invalid("module " + path + " has a mutation score outside 0 to 100 or no survivors array");
        }
    }

    /** The optional per-module duplicated lines (JAVA-1612): duplicated never exceeds total. */
    private static void duplication(JsonNode node, String path) {
        JsonNode dup = node.path("duplicatedLines");
        JsonNode total = node.path("totalLines");
        if (!dup.isIntegralNumber() || !total.isIntegralNumber() || dup.asLong() < 0 || dup.asLong() > total.asLong()) {
            throw invalid("module " + path + " has duplicated lines that are negative or above its total");
        }
    }

    /** The optional findings (JAVA-1612): bounded, each with a kind and an id, and instruments that say whether they ran. */
    private static void quality(JsonNode root) {
        if (root.has("findings")) {
            JsonNode findings = root.get("findings");
            if (!findings.isArray()) {
                throw invalid("findings must be an array");
            }
            if (findings.size() > MAX_FINDINGS) {
                throw OfficiumException.badRequest("too_many_findings",
                        "Invalid coverage report: more than " + MAX_FINDINGS + " findings");
            }
            for (JsonNode f : findings) {
                if (!f.path("kind").isTextual() || !f.path("id").isTextual()) {
                    throw invalid("a finding needs a kind and an id");
                }
            }
        }
        if (root.has("instruments")) {
            root.get("instruments").fields().forEachRemaining(e -> {
                if (!e.getValue().path("measured").isBoolean()) {
                    throw invalid("instrument " + e.getKey() + " needs a measured flag");
                }
            });
        }
    }

    private static void counts(JsonNode node, String path) {
        JsonNode covered = node.path("covered");
        JsonNode total = node.path("total");
        if (!covered.isIntegralNumber() || !total.isIntegralNumber() || covered.asLong() < 0 || total.asLong() < 0
                || covered.asLong() > total.asLong()) {
            throw invalid("module " + path + " has counts that are negative or covered above total");
        }
    }

    private static OfficiumException invalid(String why) {
        return OfficiumException.badRequest("invalid_coverage_report", "Invalid coverage report: " + why);
    }
}
