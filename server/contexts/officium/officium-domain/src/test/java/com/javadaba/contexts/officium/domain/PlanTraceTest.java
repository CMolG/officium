package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2850: the plan trace a move to Review owes, read from the card and its last send-back. */
class PlanTraceTest {

    private static final Actor AGENT = Actor.agent(UUID.randomUUID(), "worker");
    private static final UUID CARD = UUID.randomUUID();
    private static final String DESCRIPTION = "Intro\n- [ ] One\n- [x] Two\n";
    private static final String PLAN = "Base: main\n1. First\nCheck: x\n2. Second\nKnown failure modes:\n- a risk\n";
    private static final String HEAD = "Plan trace:\n| item | status | evidence |\n| --- | --- | --- |\n";

    private static CardComment comment(String text, long second) {
        return new CardComment(UUID.randomUUID(), CARD, AGENT, text, Instant.ofEpochSecond(second), null);
    }

    private static CardComment findings(String... ids) {
        StringBuilder text = new StringBuilder("Review.\n\nFindings:\n| id | severity | class | where | finding | "
                + "confidence |\n| --- | --- | --- | --- | --- | --- |\n");
        for (String id : ids) {
            text.append("| ").append(id).append(" | P1 | x | A.java:3 | y | 90 |\n");
        }
        return comment(text.toString(), 1);
    }

    private static PlanTrace.Gaps gaps(PlanTrace trace, String table) {
        return trace.gaps(List.of(comment(HEAD + table, 5)));
    }

    private static final String FULL = "| AC1 | done | test \"a\" |\n| AC2 | n/a: not testable | - |\n"
            + "| Step 1 | done | commit 1a2b3c4 |\n| Step 2 | not done: out of scope | - |\n";

    @Test
    void aCompleteTracePasses() {
        PlanTrace trace = PlanTrace.owing(DESCRIPTION, PLAN, List.of());

        assertThat(trace.owed()).containsExactly("AC1", "AC2", "Step 1", "Step 2");
        assertThat(gaps(trace, FULL).none()).isTrue();
    }

    @Test
    void aMissingStepCriterionAndFindingAreEachNamed() {
        PlanTrace trace = PlanTrace.owing(DESCRIPTION, PLAN, List.of(findings("F1", "F3")));

        PlanTrace.Gaps gaps = gaps(trace, "| AC2 | done | ok |\n| Step 1 | done | ok |\n| F1 | done | ok |\n");

        assertThat(gaps.noTable()).isFalse();
        assertThat(gaps.missing()).containsExactly("AC1", "Step 2", "F3");
        assertThat(gaps.invalid()).isEmpty();
    }

    @Test
    void aBadStatusAndADoneRowWithoutEvidenceAreNamed() {
        PlanTrace trace = PlanTrace.owing(DESCRIPTION, PLAN, List.of());

        PlanTrace.Gaps gaps = gaps(trace, "| AC1 | ok | x |\n| AC2 | done |   |\n| Step 1 | not done | x |\n"
                + "| Step 2 | n/a: | x |\n");

        assertThat(gaps.missing()).isEmpty();
        assertThat(gaps.invalid()).containsExactly(
                "AC1 (status `ok`: done, not done: <reason> or n/a: <reason>)",
                "AC2 (status `done` needs evidence)",
                "Step 1 (status `not done`: done, not done: <reason> or n/a: <reason>)",
                "Step 2 (status `n/a:`: done, not done: <reason> or n/a: <reason>)");
    }

    @Test
    void rowsMatchByPrefixLikeTheReviewMatrix() {
        PlanTrace trace = PlanTrace.owing(DESCRIPTION, PLAN, List.of(findings("F1")));

        assertThat(gaps(trace, "| **ac1** shortened | DONE | `x` |\n| `Step 1`: write it | done | y |\n"
                + "| STEP 2 | Not Done: later | - |\n| AC2 text | n/a: why | - |\n| f1 | done | z |\n").none())
                .isTrue();
    }

    @Test
    void noTableAtAllNamesEverythingOwedAndTheShape() {
        PlanTrace trace = PlanTrace.owing(DESCRIPTION, PLAN, List.of());

        PlanTrace.Gaps gaps = trace.gaps(List.of(comment("done, all green", 5)));

        assertThat(gaps.noTable()).isTrue();
        assertThat(trace.refusal(gaps)).contains("`Plan trace:` table").contains(PlanTrace.SHAPE)
                .contains("AC1, AC2, Step 1, Step 2");
    }

    @Test
    void theRefusalNamesMissingAndInvalidRowsInOneMessage() {
        PlanTrace trace = PlanTrace.owing(DESCRIPTION, PLAN, List.of());

        String text = trace.refusal(gaps(trace, "| AC1 | done | x |\n| Step 1 | ok | x |\n| AC2 | n/a: r | - |\n"));

        assertThat(text).isEqualTo("the move to Review needs a `Plan trace:` table in a comment since the card "
                + "entered work. Missing rows: Step 2. Invalid rows: Step 1 (status `ok`: done, not done: <reason> "
                + "or n/a: <reason>).");
    }

    @Test
    void aPlanWithNoNumberedLinesAndADescriptionWithNoCheckboxesOweNothing() {
        PlanTrace trace = PlanTrace.owing("Prose only.", "Base: main\nJust prose.\n", List.of());

        assertThat(trace.owed()).isEmpty();
        assertThat(trace.gaps(List.of()).none()).isTrue();
    }

    @Test
    void failureModesAreNotOwedByATrace() {
        assertThat(PlanTrace.owing(DESCRIPTION, PLAN, List.of()).owed()).noneMatch(row -> row.startsWith("KFM"));
    }

    @Test
    void theLastTraceCommentWins() {
        PlanTrace trace = PlanTrace.owing("- [ ] One\n", "", List.of());

        PlanTrace.Gaps gaps = trace.gaps(List.of(comment(HEAD + "| AC1 | ok | x |\n", 5),
                comment(HEAD + "| AC1 | done | x |\n", 6)));

        assertThat(gaps.none()).isTrue();
    }

    @Test
    void theFindingIdsComeFromTheLatestWindowCommentWithATableWhenTheSendBackHasNone() {
        CardComment early = findings("F9");
        CardComment review = findings("F1", "F2");
        CardComment sendBack = comment("Sent back to todo.\n\nF1 and F2 are blocking.", 9);

        assertThat(PlanTrace.owing("", "", List.of(early, review, sendBack)).owed()).containsExactly("F1", "F2");
        CardComment withOwn = comment("Sent back.\n\nFindings:\n| id | severity |\n| --- | --- |\n| F4 | P0 |\n", 9);
        assertThat(PlanTrace.owing("", "", List.of(review, withOwn)).owed()).containsExactly("F4");
    }

    @Test
    void theLastReviewWindowRunsFromTheReviewEntryToTheSendBack() {
        CardComment before = comment("worker note", 1);
        CardComment review = comment("review", 10);
        CardComment sendBack = comment("send-back", 12);
        CardComment after = comment("rework note", 20);

        assertThat(PlanTrace.lastReviewWindow(List.of(before, review, sendBack, after), Instant.ofEpochSecond(10),
                sendBack.id())).containsExactly(review, sendBack);
        assertThat(PlanTrace.lastReviewWindow(List.of(before), Instant.ofEpochSecond(10), UUID.randomUUID()))
                .isEmpty();
    }

    /** CXE-3's real pair: the send-back comment has no tables, the Findings table is in the review comment before it. */
    private static final String CXE3_REVIEW = """
            Evidence: Role: code-reviewer. Reviewed the JavaScript helper API and tests in the complete parent-to-1c778c0 diff on cxe-review. Node v24.15.0 reported 4/4 passing with node --test.
            Lenses: Backend library correctness and tests as code for the two added files. Testing rigor fails on missing-edge-cases. UX and polish is not applicable.

            Rules checked:
            | rule | verdict | evidence |
            | --- | --- | --- |
            | AC1 wordCount counts non-whitespace runs, including empty and whitespace-only input | violated | F1. Evidence: textstats.mjs:4. Empty input returned 1. Confidence: 100. |
            | AC3 truncate keeps at most max Unicode code points without splitting one | violated | F2. Evidence: textstats.mjs:17. Confidence: 100. |
            | Step 3 Tests for every criterion and run node --test | violated | F3. Evidence: textstats.test.mjs:5–16. Confidence: 100. |
            | KFM 1 Splitting on a single space miscounts runs of whitespace | violated | F1. Evidence: wordCount('a  b') returned 3 instead of 2. Confidence: 100. |

            Findings:
            | id | severity | class | where | finding | confidence |
            | --- | --- | --- | --- | --- | --- |
            | F1 | P1 | literal-space tokenization [public signatures] | textstats.mjs:4, textstats.mjs:10 | issue (blocking), functional correctness, AC1 and AC2. Evidence: wordCount('') returned 1 and firstWord('  one two') returned an empty string. Both helpers must use runs of non-whitespace as words. | 100 |
            | F2 | P1 | UTF-16 indexing [public signatures] | textstats.mjs:17 | issue (blocking), functional correctness, AC3. Evidence: truncate('😀x', 1) returned U+D83D. Count Unicode code points in both the boundary check and prefix selection. | 100 |
            | F3 | P1 | missing edge cases [tests as code] | textstats.test.mjs:5 | issue (blocking), functional correctness and test coverage. The suite also lacks coverage of the planned invalid-max error. | 100 |

            Class sweep:
            | id | searched | instances |
            | --- | --- | --- |
            | F1 | Repository-wide rg for wordCount, firstWord and split calls. | textstats.mjs:4 and textstats.mjs:10 are the only literal-space tokenization sites. |

            Remediation plan:
            | finding | fix | test (red then green) | check |
            | --- | --- | --- | --- |
            | F1 | Use whitespace-aware tokenization in both word helpers. | Mixed separators return the right count. | node --test textstats.test.mjs |
            """;
    private static final String CXE3_SEND_BACK = """
            Sent back to todo: acceptance-unmet, contract-unmet, tests-missing-or-red, plan-not-followed

            Three P1 blocking findings. The review comment above contains the coverage matrix, class sweep, and remediation plan.

            F1 · issue (blocking) · P1 · AC1 and AC2 · textstats.mjs:4 and :10. Both word helpers tokenize on a literal space.
            F2 · issue (blocking) · P1 · AC3 · textstats.mjs:17. The shortcut and slice use UTF-16 code units.
            F3 · issue (blocking) · P1 · Step 3 and feature test exit · textstats.test.mjs:5–22. The committed suite lacks the planned cases.
            """;

    @Test
    void cxe3SendBackOwesTheFindingsOfTheReviewCommentBeforeIt() {
        List<CardComment> window = List.of(comment(CXE3_REVIEW, 18), comment(CXE3_SEND_BACK, 19));

        PlanTrace trace = PlanTrace.owing("- [ ] One\n", "Steps:\n1. Write it. Check: `node --test`\n", window);

        assertThat(trace.owed()).containsExactly("AC1", "Step 1", "F1", "F2", "F3");
    }
}
