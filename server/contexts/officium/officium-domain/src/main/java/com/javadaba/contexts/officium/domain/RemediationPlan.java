package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The {@code Remediation plan:} table of a send-back comment (card://JAVA-2849, review protocol section 5): one row
 * per blocking finding, {@code | finding | fix | test (red then green) | check |}. Extra columns are ignored; no
 * table, or a row with fewer than four cells or an empty instruction, is no row. The table is read with the same row parsing as
 * {@link ReviewMatrix}'s findings.
 */
public final class RemediationPlan {

    private static final Pattern LABEL = Pattern.compile("(?m)^\\s*(?:[-*]\\s+)?\\**Remediation plan\\**:\\**.*$");
    private static final Pattern RULES_LABEL = Pattern.compile("(?m)^\\s*(?:[-*]\\s+)?\\**Rules checked\\**:\\**.*$");

    private static final Pattern FINDINGS_LABEL = Pattern.compile("(?m)^\\s*(?:[-*]\\s+)?\\**Findings\\**:\\**.*$");

    /** The shape a refusal quotes. */
    public static final String SHAPE = "`Remediation plan:` then `| finding | fix | test (red then green) | check |`, "
            + "one row per finding id";

    /** One row: the finding id(s) it answers, the fix for the whole class, the test, and the command that runs it. */
    public record Row(String finding, String fix, String test, String check) {
    }

    /** The authoritative review text and the complete instructions for its findings. */
    public record Resolved(String findings, List<Row> plan) {
    }

    private RemediationPlan() {
    }

    /**
     * card://JAVA-2849: validation and handoff must agree on every accepted instruction. The last coverage comment
     * defines the current findings. Legacy reviews without coverage use their last findings comment. Complete rows
     * accumulate across the window, oldest first; the last complete row for an id corrects only that id. Equal-time
     * comments retain their supplied order, and later rows win within a table. Output follows the findings' order.
     */
    public static Resolved resolve(List<CardComment> window) {
        return resolve(window, null);
    }

    /** The prepared send-back supplements posted findings, even when it carries its own coverage table. */
    public static Resolved resolve(List<CardComment> window, CardComment summary) {
        String checked = null;
        String findings = null;
        String last = null;
        var byId = new LinkedHashMap<String, Row>();
        for (CardComment comment : window.stream().sorted(java.util.Comparator.comparing(CardComment::createdAt))
                .toList()) {
            String text = comment.text();
            if (text == null) {
                continue;
            }
            last = text;
            if (RULES_LABEL.matcher(text).find()) {
                checked = text;
            }
            if (ReviewMatrix.hasFindings(text)) {
                findings = text;
            }
            addRows(byId, text);
        }
        String review = checked != null ? checked : findings != null ? findings : last;
        if (summary != null) {
            review = checked == null && ReviewMatrix.hasFindings(summary.text())
                    ? summary.text()
                    : supplement(review, summary.text());
            addRows(byId, summary.text());
        }
        List<String> ids = review == null ? List.of() : ReviewMatrix.findingIds(review);
        List<Row> plan = ids.isEmpty()
                ? List.copyOf(byId.values())
                : ids.stream().filter(byId::containsKey).map(byId::get).toList();
        return new Resolved(review, plan);
    }

    private static void addRows(LinkedHashMap<String, Row> byId, String text) {
        for (Row row : rows(text)) {
            for (String id : covered(List.of(row))) {
                byId.put(id, new Row(id, row.fix(), row.test(), row.check()));
            }
        }
    }

    private static String supplement(String review, String summary) {
        if (review == null) {
            return summary;
        }
        if (summary == null) {
            return review;
        }
        Set<String> seen = new LinkedHashSet<>(ReviewMatrix.findingIds(review));
        List<String> added = new ArrayList<>();
        for (String line : ReviewMatrix.tableLines(summary, FINDINGS_LABEL)) {
            List<List<String>> data = ReviewMatrix.dataRows(List.of(line), "id");
            if (!data.isEmpty() && seen.add(data.getFirst().getFirst().toUpperCase(Locale.ROOT))) {
                added.add(line);
            }
        }
        if (added.isEmpty()) {
            return review;
        }
        var label = FINDINGS_LABEL.matcher(review);
        List<String> table = ReviewMatrix.tableLines(review, FINDINGS_LABEL);
        if (!label.find() || table.isEmpty()) {
            return review + "\n\nFindings:\n| id | severity | class | where | finding | confidence |\n"
                    + "| --- | --- | --- | --- | --- | --- |\n" + String.join("\n", added);
        }
        int end = label.end();
        for (String line : table) {
            end = review.indexOf(line, end) + line.length();
        }
        return review.substring(0, end) + "\n" + String.join("\n", added) + review.substring(end);
    }

    /** The rows of {@code comment}'s table, in order; empty when there is none or it cannot be read. */
    public static List<Row> rows(String comment) {
        List<Row> rows = new ArrayList<>();
        if (comment == null) {
            return rows;
        }
        for (String line : ReviewMatrix.tableLines(comment, LABEL)) {
            List<String> cells = ReviewMatrix.cells(line, true);
            String finding = cells.isEmpty() ? "" : ReviewMatrix.clean(cells.get(0));
            if (cells.size() < 4 || finding.isEmpty() || finding.equalsIgnoreCase("finding")
                    || cells.stream().allMatch(cell -> cell.matches(":?-{2,}:?"))) {
                continue;
            }
            if (cells.subList(1, 4).stream().anyMatch(cell -> ReviewMatrix.clean(cell).isBlank())) {
                continue;
            }
            rows.add(new Row(finding, cells.get(1), cells.get(2), unticked(cells.get(3))));
        }
        return rows;
    }

    /** Whether {@code comment} holds a readable {@code Remediation plan:} table. */
    public static boolean has(String comment) {
        return !rows(comment).isEmpty();
    }

    /** The finding ids {@code F<n>} the rows answer, upper case, each once; a row may name several. */
    public static List<String> covered(List<Row> rows) {
        Set<String> ids = new LinkedHashSet<>();
        for (Row row : rows) {
            for (String id : row.finding().split("[,;/&\\s]+")) {
                if (!id.isBlank()) {
                    ids.add(id.toUpperCase(Locale.ROOT));
                }
            }
        }
        return List.copyOf(ids);
    }

    /** A check command without the code ticks that wrap it. */
    private static String unticked(String cell) {
        return cell.length() > 1 && cell.startsWith("`") && cell.endsWith("`")
                ? cell.substring(1, cell.length() - 1).strip()
                : cell;
    }
}
