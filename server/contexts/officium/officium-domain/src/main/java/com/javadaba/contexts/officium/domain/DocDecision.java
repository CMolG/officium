package com.javadaba.contexts.officium.domain;

import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Accepted decisions keep their original Markdown, including whitespace (card://JAVA-2889). */
public final class DocDecision {
    private DocDecision() {
    }

    public static boolean isDecision(DocPage page) {
        return page != null && "decision".equals(fields(page).get("type"));
    }

    public static String status(DocPage page) {
        return Objects.toString(fields(page).get("status"), "");
    }

    public static String predecessor(DocPage page) {
        Object value = fields(page).get("supersedes");
        return value == null || value.equals("null") ? null : value.toString();
    }

    public static void requireEdit(DocPage before, DocPage after) {
        if (isDecision(before) && !status(before).equals("proposed")) {
            boolean statusAllowed = status(before).equals(status(after))
                    || !status(before).equals("deprecated") && status(after).equals("deprecated");
            if (!before.title().equals(after.title()) || !statusAllowed
                    || !withoutStatus(before.body()).equals(withoutStatus(after.body()))) {
                throw OfficiumException.conflict("decision_immutable",
                        "Accepted decision content cannot change. Create a proposed replacement instead.");
            }
            return;
        }
        if (!isDecision(after)) {
            return;
        }
        var invalid = DocLint.lint(after.body()).stream().filter(f -> f.rule().startsWith("frontmatter.")).toList();
        if (!invalid.isEmpty()) {
            throw OfficiumException.badRequest("decision_invalid", invalid.getFirst().message());
        }
        if (!Objects.equals(fields(after).get("supersededBy"), "null")
                || !java.util.Set.of("proposed", "accepted").contains(status(after))) {
            throw OfficiumException.conflict("decision_relationship_invalid",
                    "Start a decision as proposed or accepted. Only accepting a replacement writes superseded status and its backlink.");
        }
    }

    public static boolean accepting(DocPage before, DocPage after) {
        return isDecision(after) && status(after).equals("accepted")
                && (before == null || !isDecision(before) || status(before).equals("proposed"));
    }

    public static void requirePredecessor(DocPage current, DocPage successor) {
        if (!successor.lifecycle().published() || successor.lifecycle().archived()
                || successor.lifecycle().trashed() || successor.template()) {
            throw OfficiumException.conflict("decision_successor_ineligible",
                    "The replacement must be a published live decision page, not a template. Publish it first.");
        }
        if (current.id().equals(successor.id()) || !isDecision(current) || !status(current).equals("accepted")
                || !Objects.equals(fields(current).get("supersededBy"), "null")
                || !current.projectId().equals(successor.projectId()) || current.lifecycle().archived()
                || current.template() || !current.lifecycle().published()) {
            throw OfficiumException.conflict("decision_predecessor_ineligible",
                    "The predecessor must be a current accepted decision distinct from its replacement.");
        }
    }

    public static String superseded(DocPage page, String successor) {
        String body = replaceField(replaceField(page.body(), "status", "superseded"), "supersededBy", successor);
        var fields = DocFrontmatter.of(body);
        if (!"superseded".equals(fields.get("status")) || !successor.equals(fields.get("supersededBy"))) {
            throw OfficiumException.conflict("decision_relationship_invalid",
                    "The predecessor could not record its replacement. Check its decision metadata.");
        }
        return body;
    }

    private static Map<String, Object> fields(DocPage page) {
        return DocFrontmatter.of(page.body());
    }

    private static String withoutStatus(String body) {
        return replaceField(body, "status", "");
    }

    private static String replaceField(String body, String field, String value) {
        // Only the opening YAML block is mutable. A code sample's status line is accepted text too.
        int close = -1;
        int start = body.indexOf('\n') + 1;
        while (start > 0 && start < body.length()) {
            int end = body.indexOf('\n', start);
            if (end < 0)
                end = body.length();
            // Match DocLint.frontmatter's stripped delimiter without normalizing accepted Markdown.
            if (body.substring(start, end).strip().equals("---")) {
                close = start;
                break;
            }
            start = end < body.length() ? end + 1 : 0;
        }
        if (close < 0) {
            return body;
        }
        String header = body.substring(0, close);
        var pattern = Pattern.compile("(?m)^" + Pattern.quote(field) + ":[^\\r\\n]*");
        return pattern.matcher(header).replaceAll(java.util.regex.Matcher.quoteReplacement(field + ": " + value))
                + body.substring(close);
    }
}
