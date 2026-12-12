package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reviewer's contract on holdout checks (card://JAVA-2156), modeled on {@link ReviewChecklist}: an agent's approval
 * of an {@code ai} card that has holdout checks is refused unless a comment posted since the card entered Review has a
 * {@code Holdout checks:} line and a table {@code | check | verdict | evidence |} with a row for every label. A
 * {@code fail} row is a send-back with {@code acceptance-unmet}, not an approval. A person is never refused.
 */
public final class HoldoutContract {

    public static final String HOLDOUT_LINE = "Holdout checks:";
    public static final String FAILED = "holdout_check_failed";

    private static final Pattern LINE = Pattern.compile("(?m)^\\s*(?:[-*]\\s+)?\\**Holdout checks\\**:\\**.*$");
    private static final Set<String> VERDICTS = Set.of("pass", "fail", "not verified");

    /** One answered row: the label (upper case) and its verdict. */
    public record Answer(String label, String verdict) {
    }

    private HoldoutContract() {
    }

    public static void require(ActorKind actor, Card card, Status to, List<HoldoutCheck> checks,
            Supplier<List<CardComment>> commentsSinceReview) {
        if (checks.isEmpty() || !ReviewQuality.isApproval(card.status(), to) || card.category() == Category.EPIC
                || !CategoryContracts.gated(actor, card.executor())) {
            return;
        }
        String answered = null;
        for (CardComment comment : commentsSinceReview.get()) {
            if (CategoryContracts.hasLine(LINE, comment.text())) {
                answered = comment.text();
            }
        }
        List<Answer> answers = answered == null ? List.of() : answers(answered);
        List<String> missing = checks.stream().map(HoldoutCheck::label)
                .filter(label -> answers.stream().noneMatch(a -> a.label().equals(label))).toList();
        if (!missing.isEmpty()) {
            throw OfficiumException.conflict(CategoryContracts.CONTRACT_UNMET, "review contract, holdout checks: this "
                    + "card has holdout checks and an approval answers each one. Comment on the card (cards.comment) a "
                    + "line `" + HOLDOUT_LINE + "` then a table `| check | pass / fail / not verified | evidence |`, "
                    + "one row per label, then move it to " + to.wire() + " again. Unanswered: "
                    + String.join(", ", missing));
        }
        answers.stream().filter(a -> a.verdict().equals("fail")).findFirst().ifPresent(a -> {
            throw OfficiumException.conflict(FAILED, "a failed holdout check is a send-back: move it back with "
                    + "`reviewReturn` (reason acceptance-unmet, `holdoutFailures`), not an approval. Failed: "
                    + a.label());
        });
    }

    /** The answered rows after the {@code Holdout checks:} line: a row counts when its second cell is a verdict. */
    public static List<Answer> answers(String comment) {
        List<Answer> rows = new ArrayList<>();
        Matcher label = LINE.matcher(comment);
        if (!label.find()) {
            return rows;
        }
        List<String> lines = comment.substring(label.end()).lines().dropWhile(String::isBlank)
                .takeWhile(line -> line.trim().startsWith("|")).toList();
        for (String line : lines) {
            String[] cells = line.trim().split("\\|", -1);
            if (cells.length < 3) {
                continue;
            }
            String verdict = clean(cells[2]);
            if (VERDICTS.contains(verdict)) {
                rows.add(new Answer(clean(cells[1]).toUpperCase(Locale.ROOT), verdict));
            }
        }
        return rows;
    }

    private static String clean(String cell) {
        return cell.replace("*", "").replace("`", "").trim().toLowerCase(Locale.ROOT);
    }
}
