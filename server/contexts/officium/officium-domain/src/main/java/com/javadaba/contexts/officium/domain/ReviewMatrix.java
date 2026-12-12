package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The coverage a review owes a card (card://JAVA-2848, review protocol section 5): one {@code Rules checked:} row per
 * acceptance criterion ({@code AC<n>}, the description's n-th checkbox line), per numbered plan step ({@code Step <n>})
 * and per known failure mode ({@code KFM <n>}). A row matches by its prefix, case-insensitive, bold or in backticks;
 * the text after the prefix may be shortened or absent. {@code Exit:} rows are recognized and never required.
 */
public final class ReviewMatrix {

    private static final Pattern CHECKBOX = Pattern.compile("^\\s*(?:[-*+]|\\d+[.)])\\s+\\[[ xX]]");
    private static final Pattern STEP = Pattern.compile("^\\d+[.)]\\s+");
    private static final Pattern KFM_LABEL = Pattern.compile("(?i)^[-*]?\\s*\\**Known failure modes\\**:\\**\\s*(.*)$");
    private static final Pattern LIST_ITEM = Pattern.compile("^(?:[-*+]|\\d+[.)])\\s+\\S.*$");
    private static final Pattern LABEL_LINE = Pattern.compile("^\\**[A-Z][A-Za-z ]{1,40}\\**:.*$");
    private static final Pattern ROW = Pattern.compile("(?i)^(ac|step|kfm)\\s*(\\d+)(?!\\d)");
    private static final Pattern FINDINGS = Pattern.compile("(?m)^\\s*(?:[-*]\\s+)?\\**Findings\\**:\\**.*$");
    private static final Pattern FINDING_ID = Pattern.compile("(?i)^f\\d+$");
    private static final Pattern PATH_LINE = Pattern.compile("[\\w@./\\\\-]+:\\d+(?:[-:,]\\d+)*");
    private static final Pattern CAPTURE = Pattern
            .compile("(?i)1512x860|390x844|capture|screenshot|\\.(?:png|webp|jpe?g)\\b");

    /** The shape the refusals quote when a table cannot be read. */
    public static final String RULES_SHAPE = "`Rules checked:` then `| rule | pass / violated / not verified / "
            + "not applicable | evidence |`, one row per item, its row starting `AC<n>`, `Step <n>` or `KFM <n>`";
    public static final String FINDINGS_SHAPE = "`Findings:` then `| id | severity | class | where | finding | "
            + "confidence |`, one row per blocking finding: id F<n>, severity P0 or P1, where a `path:line` or a capture";

    private final List<String> expected;

    private ReviewMatrix(List<String> expected) {
        this.expected = expected;
    }

    /** The rows a review of the card owes, in order: criteria, then steps, then failure modes. */
    public static ReviewMatrix of(String description, String actionPlan) {
        List<String> rows = new ArrayList<>();
        int criteria = description == null
                ? 0
                : (int) description.lines().filter(line -> CHECKBOX.matcher(line).find()).count();
        for (int i = 1; i <= criteria; i++) {
            rows.add("AC" + i);
        }
        List<String> lines = actionPlan == null ? List.of() : actionPlan.lines().map(String::strip).toList();
        boolean[] inKfm = new boolean[lines.size()];
        int kfms = failureModes(lines, inKfm);
        int steps = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (!inKfm[i] && STEP.matcher(lines.get(i)).find()) {
                steps++;
                rows.add("Step " + steps);
            }
        }
        for (int i = 1; i <= kfms; i++) {
            rows.add("KFM " + i);
        }
        return new ReviewMatrix(List.copyOf(rows));
    }

    /** Counts the items under {@code Known failure modes:} and marks the lines that block holds. */
    private static int failureModes(List<String> lines, boolean[] inKfm) {
        for (int i = 0; i < lines.size(); i++) {
            Matcher label = KFM_LABEL.matcher(lines.get(i));
            if (!label.matches()) {
                continue;
            }
            inKfm[i] = true;
            int items = 0;
            for (int j = i + 1; j < lines.size() && !lines.get(j).isBlank()
                    && !LABEL_LINE.matcher(lines.get(j)).matches(); j++) {
                inKfm[j] = true;
                if (LIST_ITEM.matcher(lines.get(j)).matches()) {
                    items++;
                }
            }
            return items > 0 ? items : label.group(1).isBlank() ? 0 : 1;
        }
        return 0;
    }

    /** Every row the review owes. */
    public List<String> expected() {
        return expected;
    }

    /** The rows {@code commentText}'s {@code Rules checked:} table lacks, in the order they are owed. */
    public List<String> missing(String commentText) {
        Set<String> present = new LinkedHashSet<>();
        for (ReviewChecklist.Row row : ReviewChecklist.rows(commentText)) {
            String label = labelOf(row.rule());
            if (label != null) {
                present.add(label);
            }
        }
        return expected.stream().filter(row -> !present.contains(row)).toList();
    }

    /** The row a rule cell names ({@code AC2}, {@code Step 3}, {@code KFM 1}), or null for any other rule. */
    static String labelOf(String ruleCell) {
        String text = ruleCell.replace("*", "").replace("`", "").strip();
        Matcher match = ROW.matcher(text);
        if (!match.find()) {
            return null;
        }
        String kind = match.group(1).toLowerCase(Locale.ROOT);
        return (kind.equals("ac") ? "AC" : kind.equals("step") ? "Step " : "KFM ") + Integer.parseInt(match.group(2));
    }

    /**
     * What the {@code Findings:} table of {@code commentText} lacks, one sentence each: a row without an id
     * {@code F<n>}, a severity other than P0 or P1, or a {@code where} that is neither a {@code path:line} nor a
     * capture; or no readable table at all.
     */
    public static List<String> findingsProblems(String commentText) {
        List<String> problems = new ArrayList<>();
        List<String> lines = tableLines(commentText, FINDINGS);
        int rows = 0;
        for (List<String> cells : dataRows(lines, "id")) {
            rows++;
            String id = cells.get(0);
            String name = FINDING_ID.matcher(id).matches() ? id : "row `" + id + "`";
            if (name.startsWith("row")) {
                problems.add(name + " has no id F<n>");
            }
            String severity = cells.size() > 1 ? cells.get(1).toUpperCase(Locale.ROOT) : "";
            if (!severity.equals("P0") && !severity.equals("P1")) {
                problems.add(name + " has severity `" + severity + "`: P0 or P1");
            }
            String where = cells.size() > 3 ? cells.get(3) : "";
            if (!PATH_LINE.matcher(where).find() && !CAPTURE.matcher(where).find()) {
                problems.add(name + " has no `where`: a `path:line` or a capture");
            }
        }
        if (rows == 0) {
            problems.add("no readable `Findings:` table, expected " + FINDINGS_SHAPE);
        }
        return problems;
    }

    /** The table lines after the {@code label} line: the blank lines skipped, then the consecutive pipe lines. */
    static List<String> tableLines(String commentText, Pattern label) {
        Matcher found = label.matcher(commentText);
        return !found.find()
                ? List.of()
                : commentText.substring(found.end()).lines().dropWhile(String::isBlank)
                        .takeWhile(line -> line.strip().startsWith("|")).toList();
    }

    /** The cells of each table line but the header (its first cell is {@code headerFirst}) and the separator. */
    static List<List<String>> dataRows(List<String> lines, String headerFirst) {
        List<List<String>> rows = new ArrayList<>();
        for (String line : lines) {
            List<String> cells = cells(line, false);
            if (cells.isEmpty() || clean(cells.get(0)).equalsIgnoreCase(headerFirst)
                    || cells.stream().allMatch(cell -> cell.matches(":?-{2,}:?"))) {
                continue;
            }
            rows.add(cells);
        }
        return rows;
    }

    /** The ids {@code F<n>} of the {@code Findings:} table, in order, each once. */
    static List<String> findingIds(String commentText) {
        Set<String> ids = new LinkedHashSet<>();
        for (List<String> cells : dataRows(tableLines(commentText, FINDINGS), "id")) {
            String id = clean(cells.get(0));
            if (FINDING_ID.matcher(id).matches()) {
                ids.add(id.toUpperCase(Locale.ROOT));
            }
        }
        return List.copyOf(ids);
    }

    /** Whether {@code commentText} holds a {@code Findings:} table with at least one row id {@code F<n>}. */
    public static boolean hasFindings(String commentText) {
        return !findingIds(commentText).isEmpty();
    }

    static String clean(String cell) {
        return cell.replace("*", "").replace("`", "").strip();
    }

    /** A table row's cells without the outer pipes: stripped of bold and code marks, or only of whitespace. */
    static List<String> cells(String line, boolean raw) {
        String[] parts = line.strip().split("\\|", -1);
        List<String> cells = new ArrayList<>();
        for (int i = 1; i < parts.length - (line.strip().endsWith("|") ? 1 : 0); i++) {
            cells.add(raw ? parts[i].strip() : clean(parts[i]));
        }
        return cells;
    }
}
