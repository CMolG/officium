package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2849: the {@code Remediation plan:} table of review-protocol.md section 5, read into rows. */
class RemediationPlanTest {

    private static CardComment comment(long second, String text) {
        return new CardComment(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(),
                Actor.agent(java.util.UUID.randomUUID(), "reviewer"), text, java.time.Instant.ofEpochSecond(second),
                null);
    }

    @Test
    void correctionsFollowChronologyEvenWhenRepositoryOrderIsReversed() {
        String header = "Remediation plan:\n| finding | fix | test | check |\n| --- | --- | --- | --- |\n";
        CardComment original = comment(1, header + "| F1, F2 | original | red then green | check |\n");
        CardComment correction = comment(2, header + "| f1 | corrected | new test | new check |\n");

        assertThat(RemediationPlan.resolve(List.of(correction, original)).plan()).containsExactly(
                new RemediationPlan.Row("F1", "corrected", "new test", "new check"),
                new RemediationPlan.Row("F2", "original", "red then green", "check"));
    }

    @Test
    void equalTimeCorrectionsUseSuppliedCommentOrderAndLaterRowsWin() {
        String header = "Remediation plan:\n| finding | fix | test | check |\n| --- | --- | --- | --- |\n";
        CardComment original = comment(1, header + "| F1 | original | red | check |\n");
        CardComment correction = comment(1, header + "| F1 | intermediate | red | check |\n"
                + "| F1 | corrected | green | new check |\n");

        assertThat(RemediationPlan.resolve(List.of(original, correction)).plan()).containsExactly(
                new RemediationPlan.Row("F1", "corrected", "green", "new check"));
        assertThat(RemediationPlan.resolve(List.of()).plan()).isEmpty();
        assertThat(RemediationPlan.resolve(List.of()).findings()).isNull();
    }

    private static final String TWO_FINDINGS = "Rules checked:\n| rule | verdict | evidence |\n"
            + "| --- | --- | --- |\n| Exit | violated | details |\n\n"
            + "Findings:\n| id | severity | class | where | finding | confidence |\n"
            + "| --- | --- | --- | --- | --- | --- |\n"
            + "| F1 | P1 | selection | A.java:1 | original one | 100 |\n"
            + "| F2 | P1 | selection | A.java:2 | original two | 100 |\n";
    private static final String PLAN = "\nRemediation plan:\n| finding | fix | test | check |\n"
            + "| --- | --- | --- | --- |\n";

    @Test
    void summaryCoverageSupplementsPostedDetailsAndCorrectsOnlyItsNamedPlanIds() {
        var posted = comment(1, TWO_FINDINGS + PLAN + "| F1, F2 | shared fix | red then green | check |\n");
        var summary = comment(2, TWO_FINDINGS.replace(
                "| F2 | P1 | selection | A.java:2 | original two | 100 |\n", "")
                .replace("original one", "summary one") + PLAN
                + "| F1 | corrected fix | corrected test | corrected check |\n");
        var resolved = RemediationPlan.resolve(List.of(posted), summary);
        assertThat(resolved.findings()).contains("original one", "original two").doesNotContain("summary one");
        assertThat(resolved.plan()).containsExactly(
                new RemediationPlan.Row("F1", "corrected fix", "corrected test", "corrected check"),
                new RemediationPlan.Row("F2", "shared fix", "red then green", "check"));
    }

    @Test
    void newSummaryFindingsAppendOnceAndCompleteRowsRetainFindingOrder() {
        var posted = comment(1, TWO_FINDINGS + PLAN + "| F1 | fix one | test one | check one |\n");
        String added = "| F3 | P1 | selection | A.java:3 | original three | 100 |\n";
        var summary = comment(3, TWO_FINDINGS + added + added + PLAN
                + "| F3 | fix three | test three | check three |\n");
        var resolved = RemediationPlan.resolve(List.of(posted,
                comment(2, PLAN + "| F2 | fix two | test two | check two |\n")), summary);
        assertThat(resolved.findings()).contains("original one", "original two", "original three");
        assertThat(resolved.findings().split("original three", -1)).hasSize(2);
        assertThat(resolved.plan()).containsExactly(
                new RemediationPlan.Row("F1", "fix one", "test one", "check one"),
                new RemediationPlan.Row("F2", "fix two", "test two", "check two"),
                new RemediationPlan.Row("F3", "fix three", "test three", "check three"));
    }

    private static final String SECTION_5 = """
            Findings:
            | id | severity | class | where | finding | confidence |
            | --- | --- | --- | --- | --- | --- |
            | F1 | P1 | stale | List.tsx:42 | stale title | 90 |

            Remediation plan:
            | finding | fix | test (red then green) | check |
            | --- | --- | --- | --- |
            | F1 | invalidate the cards query on every mutation the sweep found | "shows the new title after a rename" | `pnpm test -- cards` |
            """;

    /** CXE-3's review comment, copied from the board: the send-back comment itself held no tables. */
    private static final String CXE_3_REVIEW = """
            Findings:
            | id | severity | class | where | finding | confidence |
            | --- | --- | --- | --- | --- | --- |
            | F1 | P1 | literal-space tokenization [public signatures] | textstats.mjs:4, textstats.mjs:10 | issue (blocking), functional correctness, AC1 and AC2. Evidence: wordCount('') returned 1 and firstWord('  one two') returned an empty string. Both helpers must use runs of non-whitespace as words. | 100 |
            | F2 | P1 | UTF-16 indexing [public signatures] | textstats.mjs:17 | issue (blocking), functional correctness, AC3. Evidence: truncate('😀x', 1) returned U+D83D and truncate('😀x', 2) returned only the emoji. Count Unicode code points in both the boundary check and prefix selection. | 100 |
            | F3 | P1 | missing edge cases [tests as code] | textstats.test.mjs:5 | issue (blocking), functional correctness and test coverage. Evidence: the four passing tests miss the reproduced AC1–AC3 failures, contrary to Step 3 and the feature test exit. The suite also lacks coverage of the planned invalid-max error. | 100 |

            Class sweep:
            | id | searched | instances |
            | --- | --- | --- |
            | F1 | Repository-wide rg for wordCount, firstWord and split calls. Read every caller and ran empty, repeated separator, tab, newline and NBSP cases. | textstats.mjs:4 and textstats.mjs:10 are the only literal-space tokenization sites. |
            | F2 | Repository-wide rg for truncate, length and slice. Read the only truncation path and exercised zero, exact, above-boundary and astral inputs. | textstats.mjs:17 contains both the UTF-16 length guard and UTF-16 slice. |
            | F3 | Read every test and assertion at textstats.test.mjs:5–22 and matched them against the plan and all five criteria. | textstats.test.mjs:5, :9 and :13 omit whitespace or Unicode edge coverage. The rejection group at :18 covers TypeError for all helpers but omits RangeError. |

            Remediation plan:
            | finding | fix | test (red then green) | check |
            | --- | --- | --- | --- |
            | F1 | Use whitespace-aware tokenization in both word helpers and return zero or an empty string when no token exists. | Mixed separators and leading whitespace return the right count and first word. Empty input and whitespace-only input return zero or an empty string. These assertions fail on the current split sites. | node --test textstats.test.mjs |
            | F2 | Select the prefix using code-point iteration, including the decision to return the full string. Preserve the existing input guards. | truncate('😀x', 1) returns the full emoji and max 2 returns the whole text. Both assertions fail on the current code. | node --test textstats.test.mjs |
            | F3 | Commit the edge-case tests for both helper families, retain the TypeError tests, and add RangeError cases for invalid max. | The mixed-whitespace and astral boundary regressions above fail on 1c778c0 and pass after the fixes. Add explicit assertions for zero max, whitespace-only text and invalid max. | node --test |
            """;

    @Test
    void theSectionFiveExampleIsOneRow() {
        assertThat(RemediationPlan.rows(SECTION_5)).containsExactly(new RemediationPlan.Row("F1",
                "invalidate the cards query on every mutation the sweep found",
                "\"shows the new title after a rename\"", "pnpm test -- cards"));
    }

    @Test
    void extraColumnsAreIgnoredAndRowsKeepTheirOrder() {
        String wide = "Remediation plan:\n| finding | fix | test | check | owner | notes |\n| --- | --- | --- | --- | --- | --- |\n"
                + "| F2 | fix two | test two | `./mvnw test` | me | x |\n| **F3** | fix 3 | test 3 | pnpm test | me | y |\n";

        List<RemediationPlan.Row> rows = RemediationPlan.rows(wide);

        assertThat(rows).extracting(RemediationPlan.Row::finding).containsExactly("F2", "F3");
        assertThat(rows).extracting(RemediationPlan.Row::check).containsExactly("./mvnw test", "pnpm test");
    }

    @Test
    void noTableAMalformedTableAndNoCommentAreNoRows() {
        assertThat(RemediationPlan.rows("Findings:\n| id | severity | class | where | finding | confidence |\n"))
                .isEmpty();
        assertThat(RemediationPlan.rows("Remediation plan:\nfix it all, F1")).isEmpty();
        assertThat(
                RemediationPlan.rows("Remediation plan:\n| finding | fix |\n| --- | --- |\n| F1 | only two cells |\n"))
                .isEmpty();
        assertThat(RemediationPlan.rows(null)).isEmpty();
    }

    @Test
    void aRowNamingSeveralFindingsCoversEachOfThem() {
        List<RemediationPlan.Row> rows = RemediationPlan
                .rows(SECTION_5.replace("| F1 | invalidate", "| F1, F2 | invalidate"));

        assertThat(RemediationPlan.covered(rows)).containsExactly("F1", "F2");
    }

    @Test
    void theRealCxe3ReviewCommentGivesThreeRowsOneForEachFinding() {
        List<RemediationPlan.Row> rows = RemediationPlan.rows(CXE_3_REVIEW);

        assertThat(rows).extracting(RemediationPlan.Row::finding).containsExactly("F1", "F2", "F3");
        assertThat(rows).extracting(RemediationPlan.Row::check).containsExactly("node --test textstats.test.mjs",
                "node --test textstats.test.mjs", "node --test");
        assertThat(rows.get(1).fix()).startsWith("Select the prefix using code-point iteration");
        assertThat(rows.get(1).test()).contains("truncate('\uD83D\uDE00x', 1)");
        assertThat(RemediationPlan.has(CXE_3_REVIEW)).isTrue();
        assertThat(RemediationPlan.has("Sent back: the review comment above holds the tables.")).isFalse();
    }
    @ParameterizedTest
    @CsvSource({"1, ' '", "2, ' '", "3, ' '", "1, '** **'", "2, '` `'", "3, '` `'"})
    void incompleteInstructionsDoNotProduceARow(int missing, String empty) {
        String[] cells = {"F1", "fix the class", "red then green", "pnpm test"};
        cells[missing] = empty;
        String table = "Remediation plan:\n| finding | fix | test (red then green) | check |\n"
                + "| --- | --- | --- | --- |\n| " + String.join(" | ", cells) + " |\n";

        assertThat(RemediationPlan.rows(table)).isEmpty();
        assertThat(RemediationPlan.has(table)).isFalse();
    }

}
