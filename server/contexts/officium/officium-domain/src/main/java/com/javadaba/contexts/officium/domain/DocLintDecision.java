package com.javadaba.contexts.officium.domain;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class DocLintDecision {
    static final Set<String> STATUSES = Set.of("proposed", "accepted", "superseded", "deprecated");
    private static final List<String> FIELDS = List.of("date", "card", "supersedes", "supersededBy");

    private DocLintDecision() {
    }

    static void check(Map<String, Object> fields, Map<String, Integer> lines, String[] body,
            List<DocLint.Finding> findings) {
        for (String field : FIELDS) {
            if (!fields.containsKey(field)) {
                findings.add(new DocLint.Finding("frontmatter.required", 1,
                        "A decision requires `" + field + "` in its frontmatter"));
            }
        }
        if (fields.containsKey("date")) {
            if (fields.get("date") instanceof String date) {
                checkDate("date", date, lines, findings);
            } else {
                invalid("date", lines, findings, "write an ISO calendar date as YYYY-MM-DD");
            }
        }
        if (fields.containsKey("card") && !(fields.get("card") instanceof String card
                && card.matches("[A-Z][A-Z0-9]*-\\d+"))) {
            invalid("card", lines, findings, "write a card key such as JAVA-2888");
        }
        for (String field : List.of("supersedes", "supersededBy")) {
            if (!fields.containsKey(field)) {
                continue;
            }
            String raw = body[lines.get(field)].substring(field.length() + 1).strip();
            if (raw.equals("null")) {
                continue;
            }
            if (!(fields.get(field) instanceof String path && !path.equals("null")
                    && path.matches("[a-z0-9][a-z0-9_-]*(/[a-z0-9][a-z0-9_-]*)+"))) {
                invalid(field, lines, findings, "write a project-relative decision path or explicit YAML null");
            }
        }
    }

    static void checkDate(String field, String date, Map<String, Integer> lines, List<DocLint.Finding> findings) {
        if (date == null) {
            return;
        }
        try {
            if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
                throw new DateTimeParseException("shape", date, 0);
            }
            LocalDate.parse(date);
        } catch (DateTimeParseException ex) {
            findings.add(new DocLint.Finding("frontmatter.date", lines.get(field) + 1,
                    "`" + field + "` is `" + date + "`: write the date as YYYY-MM-DD"));
        }
    }

    private static void invalid(String field, Map<String, Integer> lines, List<DocLint.Finding> findings,
            String message) {
        findings.add(new DocLint.Finding("frontmatter.value", lines.get(field) + 1, "`" + field + "`: " + message));
    }
}
