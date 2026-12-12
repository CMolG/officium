package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The plan trace a worker owes when it moves a card to Review (card://JAVA-2850, review protocol section 5): a
 * {@code Plan trace:} table with one row per numbered plan step ({@code Step <n>}), per acceptance criterion
 * ({@code AC<n>}) and per finding id of the card's last send-back ({@code F<n>}). A row matches by its prefix exactly
 * as {@link ReviewMatrix} matches its rows (case-insensitive, bold or in backticks, text after the prefix optional).
 * Its status is {@code done}, {@code not done: <reason>} or {@code n/a: <reason>}; a {@code done} row names its
 * evidence. Known failure modes are owed by the review, not by the trace.
 */
public final class PlanTrace {

    /** The shape the refusal quotes when no table can be read. */
    public static final String SHAPE = "`Plan trace:` then `| item | status | evidence |`, one row per item, its row "
            + "starting `Step <n>`, `AC<n>` or a finding id `F<n>`, its status done, not done: <reason> or n/a: <reason>";
    public static final String STATUSES = "done, not done: <reason> or n/a: <reason>";

    private static final Pattern LABEL = Pattern.compile("(?m)^\\s*(?:[-*]\\s+)?\\**Plan trace\\**:\\**.*$");
    private static final Pattern FINDING_ROW = Pattern.compile("(?i)^f(\\d+)(?!\\d)");
    private static final Pattern REASONED = Pattern.compile("(?i)^(not done|n/a)\\s*:\\s*(\\S.*)$");

    /** What a comment's trace lacks: no readable table, rows missing, rows invalid (each named). */
    public record Gaps(boolean noTable, List<String> missing, List<String> invalid) {
        public boolean none() {
            return missing.isEmpty() && invalid.isEmpty();
        }
    }

    private final List<String> owed;

    private PlanTrace(List<String> owed) {
        this.owed = owed;
    }

    /**
     * The comments of the last Review window: those posted from {@code reviewEntry} (the card's last move into
     * Review before its last send-back) up to and including the send-back's own comment {@code sendBackId}, oldest
     * first. Empty when the comment is not among {@code comments} (deleted, or the card was never sent back).
     */
    public static List<CardComment> lastReviewWindow(List<CardComment> comments, java.time.Instant reviewEntry,
            java.util.UUID sendBackId) {
        CardComment sendBack = comments.stream().filter(c -> c.id().equals(sendBackId)).findFirst().orElse(null);
        if (sendBack == null) {
            return List.of();
        }
        List<CardComment> window = new ArrayList<>(comments.stream().filter(c -> !c.id().equals(sendBackId)
                && !c.createdAt().isBefore(reviewEntry) && !c.createdAt().isAfter(sendBack.createdAt())).toList());
        window.add(sendBack);
        return window;
    }

    /**
     * The trace the card owes: its criteria and steps, then the finding ids of its last send-back. Those are read
     * from the {@code Findings:} table of the send-back's own comment (the last of {@code reviewWindow}) and, when it
     * has none, from the latest comment of the window that has one: a review often posts its tables just before the
     * send-back's summary. An empty window (never sent back) owes no finding.
     */
    public static PlanTrace owing(String description, String actionPlan, List<CardComment> reviewWindow) {
        Set<String> owed = new LinkedHashSet<>();
        for (String row : ReviewMatrix.of(description, actionPlan).expected()) {
            if (!row.startsWith("KFM")) {
                owed.add(row);
            }
        }
        for (int i = reviewWindow.size() - 1; i >= 0; i--) {
            String text = reviewWindow.get(i).text();
            List<String> ids = text == null ? List.of() : ReviewMatrix.findingIds(text);
            if (!ids.isEmpty()) {
                owed.addAll(ids);
                break;
            }
        }
        return new PlanTrace(List.copyOf(owed));
    }

    public List<String> owed() {
        return owed;
    }

    /** What the last {@code Plan trace:} among {@code comments} lacks; nothing when the card owes nothing. */
    public Gaps gaps(List<CardComment> comments) {
        if (owed.isEmpty()) {
            return new Gaps(false, List.of(), List.of());
        }
        String trace = null;
        for (CardComment comment : comments) {
            if (LABEL.matcher(comment.text()).find()) {
                trace = comment.text();
            }
        }
        List<List<String>> rows = trace == null
                ? List.of()
                : ReviewMatrix.dataRows(ReviewMatrix.tableLines(trace, LABEL), "item");
        if (rows.isEmpty()) {
            return new Gaps(true, owed, List.of());
        }
        Map<String, List<String>> byLabel = new LinkedHashMap<>();
        for (List<String> cells : rows) {
            String label = labelOf(cells.get(0));
            if (label != null) {
                byLabel.put(label, cells);
            }
        }
        List<String> missing = new ArrayList<>();
        List<String> invalid = new ArrayList<>();
        for (String item : owed) {
            List<String> cells = byLabel.get(item);
            if (cells == null) {
                missing.add(item);
                continue;
            }
            String status = cells.size() > 1 ? cells.get(1) : "";
            if (status.equalsIgnoreCase("done")) {
                if (cells.size() < 3 || String.join("|", cells.subList(2, cells.size())).isBlank()) {
                    invalid.add(item + " (status `done` needs evidence)");
                }
            } else if (!REASONED.matcher(status).matches()) {
                invalid.add(item + " (status `" + status + "`: " + STATUSES + ")");
            }
        }
        return new Gaps(false, missing, invalid);
    }

    private static String labelOf(String cell) {
        String label = ReviewMatrix.labelOf(cell);
        if (label != null) {
            return label.startsWith("KFM") ? null : label;
        }
        Matcher finding = FINDING_ROW.matcher(cell.replace("*", "").replace("`", "").strip());
        return finding.find() ? "F" + Integer.parseInt(finding.group(1)) : null;
    }

    /** The refusal text for {@code gaps}, as the move to Review reports it. */
    public String refusal(Gaps gaps) {
        StringBuilder text = new StringBuilder("the move to Review needs a `Plan trace:` table in a comment since the "
                + "card entered work.");
        if (gaps.noTable()) {
            text.append(" No comment has a readable one. Expected ").append(SHAPE).append(". Rows owed: ")
                    .append(String.join(", ", owed)).append(".");
            return text.toString();
        }
        if (!gaps.missing().isEmpty()) {
            text.append(" Missing rows: ").append(String.join(", ", gaps.missing())).append(".");
        }
        if (!gaps.invalid().isEmpty()) {
            text.append(" Invalid rows: ").append(String.join("; ", gaps.invalid())).append(".");
        }
        return text.toString();
    }
}
