package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2848: the coverage rows a review owes, read from the card, matched by prefix. */
class ReviewMatrixTest {

    private static final String DESCRIPTION = """
            ## Acceptance

            - [ ] A send-back missing a criterion row answers `contract_unmet`.
            - [x] With the setting off, every existing review test passes unchanged.
            * [ ] The contract page is updated.
            """;
    private static final String PLAN = """
            Base: wt/JAVA-2842
            1. Add the setting. check: `SettingTest`
            2) Add the matrix
            Check: `MatrixTest`
            3. Gate the send-back. check: `SendBackTest`
            Acceptance:
            - Does it refuse?
            Known failure modes:
            - criteria matched too strictly, so honest reviews are refused
            - a table the parser cannot read
            """;

    private static final String REAL_REVIEW = """
            Rules checked:
            | rule | verdict | evidence |
            | --- | --- | --- |
            | **AC1** send-back names the criterion | pass | SendBackCoverageTest |
            | `AC2` | pass | ReviewChecklistTest, 12 passed |
            | ac3 contract page | not verified | JAVA-9 |
            | Step 1 | pass | ExhaustiveReviewSettingTest |
            | step 2 matrix | pass | ReviewMatrixTest |
            | Step 3 | pass | SendBackCoverageTest |
            | KFM 1 prefix only | pass | tested on real comments |
            | Exit: tests | pass | green |
            | architecture:layer | pass | the seam is in the domain |
            """;

    @Test
    void theCriteriaStepsAndFailureModesAreCountedFromTheCard() {
        assertThat(ReviewMatrix.of(DESCRIPTION, PLAN).expected()).containsExactly("AC1", "AC2", "AC3", "Step 1",
                "Step 2", "Step 3", "KFM 1", "KFM 2");
    }

    @Test
    void numberedFailureModesAreNotSteps() {
        String plan = "1. One\n2. Two\nKnown failure modes:\n1. first\n2. second\n3. third\n";

        assertThat(ReviewMatrix.of(null, plan).expected()).containsExactly("Step 1", "Step 2", "KFM 1", "KFM 2",
                "KFM 3");
    }

    @Test
    void anInlineFailureModeIsOneItemAndNothingAfterTheLabelIsNone() {
        assertThat(ReviewMatrix.of(null, "Known failure modes: criteria matched too strictly. Guard: prefix.")
                .expected()).containsExactly("KFM 1");
        assertThat(ReviewMatrix.of(null, "Known failure modes:\n").expected()).isEmpty();
    }

    @Test
    void aDescriptionWithNoCheckboxAndAPlanWithNoStepsNeedNoRows() {
        assertThat(ReviewMatrix.of("Just prose.\n- a bullet", "Base: main")).extracting(ReviewMatrix::expected)
                .isEqualTo(List.of());
    }

    @Test
    void aRowMatchesByItsPrefixWhateverItsCaseOrMarks() {
        assertThat(ReviewMatrix.of(DESCRIPTION, PLAN).missing(REAL_REVIEW)).containsExactly("KFM 2");
    }

    @Test
    void textAfterThePrefixMayBeShortenedOrAbsent() {
        String shortened = "Rules checked:\n| rule | verdict | evidence |\n|---|---|---|\n| AC1 | pass | x |\n"
                + "| AC2 | pass | x |\n| AC3 | pass | x |\n";

        assertThat(ReviewMatrix.of(DESCRIPTION, null).missing(shortened)).isEmpty();
    }

    @Test
    void anAc1RowIsNotAnAc10Row() {
        String description = "- [ ] a\n".repeat(10);
        String review = "Rules checked:\n| rule | verdict | evidence |\n|---|---|---|\n| AC10 | pass | x |\n";

        assertThat(ReviewMatrix.of(description, null).missing(review)).contains("AC1").doesNotContain("AC10");
    }

    @Test
    void everyMissingRowIsNamedInOrder() {
        String review = "Rules checked:\n| rule | verdict | evidence |\n|---|---|---|\n| AC2 | pass | x |\n"
                + "| Step 3 | pass | x |\n";

        assertThat(ReviewMatrix.of(DESCRIPTION, PLAN).missing(review)).containsExactly("AC1", "AC3", "Step 1",
                "Step 2", "KFM 1", "KFM 2");
    }

    @Test
    void aCommentWithNoTableLacksEverything() {
        assertThat(ReviewMatrix.of(DESCRIPTION, null).missing("Looks fine.")).containsExactly("AC1", "AC2", "AC3");
    }

    @Test
    void theFindingsTableNeedsAnIdASeverityAndAWhere() {
        String good = "Findings:\n| id | severity | class | where | finding | confidence |\n| --- | --- | --- | --- | --- | --- |\n"
                + "| F1 | P1 | stale list [stale state] | src/cards/List.tsx:42 | keeps its old title, AC2 | 90 |\n"
                + "| **F2** | `P0` | layout | capture board-390x844.png | overflows | 85 |\n";

        assertThat(ReviewMatrix.findingsProblems("Rules checked:\n\n" + good)).isEmpty();
    }

    @Test
    void everyBadFindingIsNamed() {
        String bad = "Findings:\n| id | severity | class | where | finding | confidence |\n| --- | --- | --- | --- | --- | --- |\n"
                + "| F1 | P2 | x | List.tsx:42 | y | 90 |\n"
                + "| F2 | P1 | x | somewhere in the code | y | 90 |\n"
                + "| bug | P1 | x | A.java:3 | y | 90 |\n";

        assertThat(ReviewMatrix.findingsProblems(bad)).containsExactly("F1 has severity `P2`: P0 or P1",
                "F2 has no `where`: a `path:line` or a capture", "row `bug` has no id F<n>");
    }

    @Test
    void noFindingsTableQuotesTheShape() {
        assertThat(ReviewMatrix.findingsProblems("Rules checked:\n| a | b | c |")).singleElement().satisfies(
                problem -> assertThat(problem).contains("no readable `Findings:` table")
                        .contains("| id | severity | class | where | finding | confidence |"));
    }

    /** The Rules checked: and Findings: of the JAVA-1913 review comment of 2026-12-03, as written before the prefixes. */
    private static final String JAVA_1913 = """
            Rules checked:
            | rule | verdict | evidence |
            | --- | --- | --- |
            | Seven groups and unbuilt sections | violated | Seven headings and eight plain placeholders rendered. |
            | /admin opens Feedback | pass | Chromium followed the redirect to /admin/feedback. |
            | Design artifact fidelity | not verified | The external canvas was inaccessible. |

            Screens: /var/folders/x/laptop-ready.png, /var/folders/x/phone-ready.png

            Findings:

            | # | Label | File and line | Finding and fix | Evidence | Confidence |
            | --- | --- | --- | --- | --- | --- |
            | 1 | issue (blocking, P1) [error handling] | javadaba-landing/src/lib/admin/feedback-window.ts:17-23 | Render at once. | Chromium held it. | 100 |
            """;
    /** The JAVA-1909-shaped review a reviewer writes after the protocol: prefixes, then the Findings table. */
    private static final String PROTOCOL_REVIEW = """
            Rules checked:
            | rule | verdict | evidence |
            | --- | --- | --- |
            | AC1 seven groups | violated | Products lacks the switcher |
            | AC2 | pass | Chromium followed the redirect |
            | Step 1 | pass | feedback-window.test.ts |

            Findings:
            | id | severity | class | where | finding | confidence |
            | --- | --- | --- | --- | --- | --- |
            | F1 | P1 | error handling [stale state] | javadaba-landing/src/lib/admin/feedback-window.ts:17 | a pending read hides totals | 100 |
            """;

    @Test
    void aReviewWrittenBeforeThePrefixesLacksEveryRowAndItsFindingsHaveNoIds() {
        ReviewMatrix matrix = ReviewMatrix.of("- [ ] a\n- [ ] b\n", "1. one. check: `t`\n");

        assertThat(matrix.missing(JAVA_1913)).containsExactly("AC1", "AC2", "Step 1");
        assertThat(ReviewMatrix.findingsProblems(JAVA_1913)).contains("row `1` has no id F<n>");
    }

    @Test
    void aProtocolReviewIsReadWholeFromTheSameShapes() {
        ReviewMatrix matrix = ReviewMatrix.of("- [ ] a\n- [ ] b\n", "1. one. check: `t`\n");

        assertThat(matrix.missing(PROTOCOL_REVIEW)).isEmpty();
        assertThat(ReviewMatrix.findingsProblems(PROTOCOL_REVIEW)).isEmpty();
    }
}
