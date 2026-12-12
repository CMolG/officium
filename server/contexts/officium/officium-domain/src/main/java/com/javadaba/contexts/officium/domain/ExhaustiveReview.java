package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The project's {@code exhaustiveReview} setting at work (card://JAVA-2848): with it on, an agent's review of an
 * {@code ai} card that is not an epic carries the same coverage on a send-back as on an approval. A send-back needs a
 * comment posted since the card entered Review with a {@code Rules checked:} row per criterion, step and known failure
 * mode and a {@code Findings:} table, and names its severity; an approval cannot pass a criterion left
 * {@code not verified} unless the row names an open card for a person; a card that touches the UI names a capture
 * per viewport. Off, nothing here refuses. A person is never refused. Every refusal is {@code contract_unmet}.
 */
public final class ExhaustiveReview {

    /** The setting off: every check passes. */
    public static final ExhaustiveReview OFF = new ExhaustiveReview(null);

    private static final String LAPTOP = "1512x860";
    private static final String PHONE = "390x844";
    private static final Pattern CARD_KEY = Pattern.compile("\\b[A-Z][A-Z0-9]*-\\d+\\b");
    private static final Pattern SCREENS_LINE = Pattern.compile("(?m)^\\s*(?:[-*]\\s+)?\\**Screens\\**:\\**(.*)$");
    private static final Pattern CONTINUATION = Pattern.compile("^(?:\\s+\\S.*|\\s*[-*]\\s+\\S.*)$");

    private static final String IMAGE_PATH = "[^\\s`\\[\\],;<>\"']+\\.(?i:png|webp|jpe?g)\\b(?:\\?[^\\s`\\[\\],;<>\"']+)?";
    private static final Pattern CAPTURE_REFERENCE = Pattern.compile(
            "(\\[[^\\]]*\\]\\()|`([^`]+)`|<([^<>\\r\\n]+)>|(" + IMAGE_PATH + ")");
    private static final Pattern CODE_CAPTURE = Pattern.compile("[^`\\r\\n]+\\.(?i:png|webp|jpe?g)(?:\\?[^`\\s]+)?");

    private final Predicate<String> openHumanCard;

    private ExhaustiveReview(Predicate<String> openHumanCard) {
        this.openHumanCard = openHumanCard;
    }

    /** The setting on; {@code openHumanCard} says whether a card key is an open card whose executor is a person. */
    public static ExhaustiveReview on(Predicate<String> openHumanCard) {
        return new ExhaustiveReview(openHumanCard);
    }

    public boolean enabled() {
        return openHumanCard != null;
    }

    /** Whether the gate reaches this actor and card: an agent, an {@code ai} card, never an epic. */
    public static boolean reaches(ActorKind actor, Card card) {
        return CategoryContracts.gated(actor, card.executor()) && card.category() != Category.EPIC;
    }

    /** A send-back must name its highest severity, P0 or P1 (the value is checked by {@link ReviewSeverity}). */
    public void requireSeverity(ActorKind actor, Card card, Status to, String severity) {
        if (!enabled() || !ReviewReturns.isSendBack(card.status(), to) || !reaches(actor, card)
                || severity != null && !severity.isBlank()) {
            return;
        }
        throw unmet("send-back: `reviewReturn.severity` is required, the highest severity of the findings: P0 or P1");
    }

    /** A move into Review needs the {@link PlanTrace} (card://JAVA-2850), read from this run's comments. */
    public void requirePlanTrace(ActorKind actor, Card card, Supplier<List<CardComment>> commentsThisRun,
            Supplier<List<CardComment>> lastReviewWindow) {
        if (!enabled() || !reaches(actor, card)) {
            return;
        }
        PlanTrace trace = PlanTrace.owing(card.description(), card.actionPlan(), lastReviewWindow.get());
        PlanTrace.Gaps gaps = trace.gaps(commentsThisRun.get());
        if (!gaps.none()) {
            throw unmet("entry: " + trace.refusal(gaps));
        }
    }

    /** A send-back needs the coverage comment (card://JAVA-2849: a plan row per finding too), naming every row, finding field and viewport it lacks. */
    public void requireSendBack(ActorKind actor, Card card, Status to, Supplier<List<CardComment>> sinceReview) {
        requireSendBack(actor, card, to, sinceReview, null);
    }

    /** The exact comment prepared for persistence participates in validation without replacing posted coverage. */
    public void requireSendBack(ActorKind actor, Card card, Status to, Supplier<List<CardComment>> sinceReview,
            CardComment summary) {
        if (!enabled() || !ReviewReturns.isSendBack(card.status(), to) || !reaches(actor, card)) {
            return;
        }
        List<CardComment> posted = sinceReview.get();
        String coverage = RemediationPlan.resolve(posted).findings();
        if (coverage == null || ReviewChecklist.rows(coverage).isEmpty()) {
            throw unmet("send-back: comment on the card (cards.comment) the review's coverage before sending it back, "
                    + "and no comment posted since it last entered Review has a readable table. Expected "
                    + ReviewMatrix.RULES_SHAPE + ", then " + ReviewMatrix.FINDINGS_SHAPE + ".");
        }
        RemediationPlan.Resolved remediation = RemediationPlan.resolve(posted, summary);
        String checked = remediation.findings();
        List<String> planned = RemediationPlan.covered(remediation.plan());
        ReviewMatrix matrix = ReviewMatrix.of(card.description(), card.actionPlan());
        List<String> lacking = new ArrayList<>();
        List<String> rows = matrix.missing(checked);
        if (!rows.isEmpty()) {
            lacking.add("no `Rules checked:` row for " + String.join(", ", rows));
        }
        lacking.addAll(ReviewMatrix.findingsProblems(checked));
        List<String> unplanned = ReviewMatrix.findingIds(checked).stream().filter(id -> !planned.contains(id)).toList();
        if (!unplanned.isEmpty()) {
            lacking.add("no `Remediation plan:` row for " + String.join(", ", unplanned) + " (expected "
                    + RemediationPlan.SHAPE + "; missing or incomplete fix, test, or check instructions)");
        }
        if (card.signals() != null && card.signals().contains(Signal.TOUCHES_UI)) {
            lacking.addAll(viewportProblems(checked));
        }
        if (!lacking.isEmpty()) {
            throw unmet("send-back: the review comment is missing " + String.join("; ", lacking) + ". Add them to the "
                    + "comment, then send the card back again.");
        }
    }

    /** An approval cannot pass a criterion row {@code not verified} unless its evidence names an open card for a person. */
    void requireNoUnverifiedCriteria(List<ReviewChecklist.Row> rows, Status to) {
        if (!enabled()) {
            return;
        }
        List<String> open = rows.stream()
                .filter(row -> row.verdict().equals("not verified") && !namesOpenHumanCard(row.evidence()))
                .map(row -> ReviewMatrix.labelOf(row.rule())).filter(label -> label != null && label.startsWith("AC"))
                .toList();
        if (!open.isEmpty()) {
            throw unmet("exit: an approval cannot pass " + String.join(", ", open) + " left `not verified`: verify "
                    + "it, or name in its evidence the open card for a person that blocks it (a key like JAVA-123 "
                    + "whose executor is human), then move it to " + to.wire() + " again.");
        }
    }

    /** A touches-ui approval names a capture per viewport on its {@code Screens:} line. */
    void requireViewportCaptures(String comment, String what, Status to) {
        if (!enabled()) {
            return;
        }
        List<String> problems = viewportProblems(comment);
        if (!problems.isEmpty()) {
            throw unmet(
                    "exit: a card that touches the UI needs " + String.join(" and ", problems) + " on its `Screens:` "
                            + "line: name the captures, then move it to " + to.wire() + " again.");
        }
    }

    private boolean namesOpenHumanCard(String evidence) {
        Matcher key = CARD_KEY.matcher(evidence);
        while (key.find()) {
            if (openHumanCard.test(key.group())) {
                return true;
            }
        }
        return false;
    }

    /** What the {@code Screens:} line of {@code comment} lacks: a capture at each viewport, as separate entries. */
    static List<String> viewportProblems(String comment) {
        Matcher label = SCREENS_LINE.matcher(comment);
        List<String> entries = new ArrayList<>();
        if (label.find()) {
            entries.addAll(captureEntries(label.group(1)));
            for (String line : comment.substring(label.end()).lines().skip(1).takeWhile(
                    line -> CONTINUATION.matcher(line).matches()).toList()) {
                entries.addAll(captureEntries(line));
            }
        }
        Set<String> laptop = new LinkedHashSet<>();
        Set<String> phone = new LinkedHashSet<>();
        for (String entry : entries) {
            Set<String> captures = capturesAt(entry);
            if (entry.contains(LAPTOP)) {
                laptop.addAll(captures);
            }
            if (entry.contains(PHONE)) {
                phone.addAll(captures);
            }
        }
        List<String> problems = new ArrayList<>();
        if (laptop.isEmpty()) {
            problems.add("a capture for " + LAPTOP);
        }
        if (phone.isEmpty()) {
            problems.add("a capture for " + PHONE);
        }
        if (problems.isEmpty()
                && laptop.stream().noneMatch(left -> phone.stream().anyMatch(right -> !left.equals(right)))) {
            problems.add("distinct captures for " + LAPTOP + " and " + PHONE);
        }
        return problems;
    }

    // card://JAVA-2848: punctuation inside a complete reference cannot split its viewport entry.
    private static List<String> captureEntries(String line) {
        List<String> entries = new ArrayList<>();
        Matcher reference = CAPTURE_REFERENCE.matcher(line);
        int start = 0;
        for (int i = 0; i < line.length(); i++) {
            reference.region(i, line.length());
            if (reference.lookingAt()) {
                int end = reference.group(1) == null ? reference.end() - 1 : targetEnd(line, reference.end());
                if (end >= i) {
                    i = end;
                    continue;
                }
            }
            if (line.charAt(i) == ',' || line.charAt(i) == ';') {
                entries.add(line.substring(start, i));
                start = i + 1;
            }
        }
        entries.add(line.substring(start));
        return entries;
    }

    private static Set<String> capturesAt(String entry) {
        Set<String> captures = new LinkedHashSet<>();
        Matcher reference = CAPTURE_REFERENCE.matcher(entry);
        while (reference.find()) {
            if (reference.group(1) != null) {
                int end = targetEnd(entry, reference.end());
                if (end < 0) {
                    break;
                }
                String target = markdownDestination(entry.substring(reference.end(), end).strip())
                        .replaceAll("\\\\(\\p{Punct})", "$1");
                if (!target.isEmpty()) {
                    captures.add(target);
                }
                reference.region(end + 1, entry.length());
            } else if (reference.group(2) != null) {
                String code = reference.group(2).strip();
                if (CODE_CAPTURE.matcher(code).matches()) {
                    captures.add(code);
                }
            } else if (reference.group(3) != null) {
                String target = reference.group(3);
                if (CODE_CAPTURE.matcher(target).matches()) {
                    captures.add(target);
                }
            } else {
                captures.add(rawDestination(reference.group(4)));
            }
        }
        return captures;
    }

    private static String markdownDestination(String target) {
        if (target.startsWith("<")) {
            int end = target.indexOf('>');
            return end < 0 ? "" : target.substring(1, end);
        }
        for (int i = 0; i < target.length(); i++) {
            if (target.charAt(i) == '\\') {
                i++;
            } else if (Character.isWhitespace(target.charAt(i))) {
                return target.substring(0, i);
            }
        }
        return target;
    }

    private static String rawDestination(String target) {
        // card://JAVA-2848: only unwrapped references can carry sentence punctuation outside the destination.
        int end = target.length();
        while (end > 0 && ".!?:".indexOf(target.charAt(end - 1)) >= 0) {
            end--;
        }
        target = target.substring(0, end);
        long balance = target.chars().filter(c -> c == '(').count()
                - target.chars().filter(c -> c == ')').count();
        while (balance < 0 && target.charAt(end - 1) == ')') {
            end--;
            balance++;
        }
        int start = 0;
        while (target.charAt(start) == '(' && targetEnd(target, start + 1) == end - 1) {
            start++;
            end--;
        }
        while (balance > 0 && target.charAt(start) == '(') {
            start++;
            balance--;
        }
        return target.substring(start, end);
    }

    // card://JAVA-2848: Markdown targets can contain balanced parentheses, unlike a regex's first closing match.
    private static int targetEnd(String entry, int start) {
        int depth = 1;
        char delimiter = 0;
        for (int i = start; i < entry.length(); i++) {
            char current = entry.charAt(i);
            if (current == '\\') {
                i++;
            } else if (delimiter != 0) {
                if (current == delimiter) {
                    delimiter = 0;
                }
            } else if (current == '<') {
                delimiter = '>';
            } else if ((current == '\"' || current == '\'') && i > start
                    && Character.isWhitespace(entry.charAt(i - 1))) {
                delimiter = current;
            } else if (current == '(') {
                depth++;
            } else if (current == ')' && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static OfficiumException unmet(String detail) {
        return OfficiumException.conflict(CategoryContracts.CONTRACT_UNMET, "review contract, " + detail);
    }
}
