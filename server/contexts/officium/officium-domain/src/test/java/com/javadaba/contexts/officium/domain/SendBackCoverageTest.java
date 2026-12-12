package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2848: with exhaustive review on, a send-back carries the coverage an approval does. */
class SendBackCoverageTest {

    private static final String DESCRIPTION = "## Acceptance\n- [ ] The list refreshes\n- [ ] The rail has seven groups\n";
    private static final String PLAN = "1. Refresh. check: `t`\nKnown failure modes:\n- a stale list\n";
    private static final String RULES = "Rules checked:\n| rule | verdict | evidence |\n| --- | --- | --- |\n"
            + "| AC1 | pass | x |\n| AC2 | violated | y |\n| Step 1 | pass | z |\n| KFM 1 | pass | w |\n";
    private static final String PLAN_ROWS = "\nRemediation plan:\n| finding | fix | test (red then green) | check |\n"
            + "| --- | --- | --- | --- |\n| F1 | refresh on every mutation | \"shows the new title\" | `pnpm test` |\n";
    private static final String FINDINGS = "\nFindings:\n| id | severity | class | where | finding | confidence |\n"
            + "| --- | --- | --- | --- | --- | --- |\n| F1 | P1 | stale | src/List.tsx:42 | stale title, AC2 | 90 |\n"
            + PLAN_ROWS;
    private static final ExhaustiveReview ON = ExhaustiveReview.on(key -> false);

    private static Card card(Executor executor, Category category, List<Signal> signals) {
        Instant now = Instant.EPOCH;
        return new Card(UUID.randomUUID(), UUID.randomUUID(), "OFF-1", 1, "Title", DESCRIPTION, PLAN, Status.REVIEW,
                RunState.IDLE, Priority.MEDIUM, executor, category, 0, 0, null, List.of(), List.of(), 1, now, now,
                null, null, null, null, null, null, 0, signals, null);
    }

    private static CardComment comment(String text) {
        return new CardComment(UUID.randomUUID(), UUID.randomUUID(), Actor.agent(UUID.randomUUID(), "claude"), text,
                Instant.EPOCH, null);
    }

    private static void sendBack(ExhaustiveReview gate, Card card, ActorKind actor, String... comments) {
        gate.requireSendBack(actor, card, Status.TODO, () -> java.util.Arrays.stream(comments)
                .map(SendBackCoverageTest::comment).toList());
    }

    private static Card ai() {
        return card(Executor.AI, Category.FEATURE, List.of());
    }

    @Test
    void aSendBackWithFullCoverageIsAccepted() {
        assertThatCode(() -> sendBack(ON, ai(), ActorKind.AGENT, RULES + FINDINGS)).doesNotThrowAnyException();
    }

    @Test
    void aMissingCriterionRowIsRefusedNamingIt() {
        String withoutAc2 = RULES.replace("| AC2 | violated | y |\n", "");

        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, withoutAc2 + FINDINGS))
                .isInstanceOfSatisfying(OfficiumException.class, ex -> {
                    assertThat(ex.code()).isEqualTo("contract_unmet");
                    assertThat(ex.httpStatus()).isEqualTo(409);
                    assertThat(ex.getMessage()).contains("no `Rules checked:` row for AC2")
                            .doesNotContain("AC1,").doesNotContain("Step 1");
                });
    }

    @Test
    void everyMissingRowAndFindingFieldIsNamedAtOnce() {
        String sparse = "Rules checked:\n| rule | verdict | evidence |\n| --- | --- | --- |\n| AC1 | pass | x |\n"
                + "\nFindings:\n| id | severity | class | where | finding | confidence |\n| --- | --- | --- | --- | --- | --- |\n"
                + "| 1 | P3 | x | nowhere | y | 90 |\n";

        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, sparse))
                .hasMessageContaining("AC2, Step 1, KFM 1")
                .hasMessageContaining("row `1` has no id F<n>")
                .hasMessageContaining("severity `P3`: P0 or P1")
                .hasMessageContaining("no `where`: a `path:line` or a capture");
    }

    @Test
    void noFindingsTableIsRefusedQuotingTheShape() {
        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, RULES))
                .hasMessageContaining("no readable `Findings:` table")
                .hasMessageContaining("| id | severity | class | where | finding | confidence |");
    }

    @Test
    void noReadableTableIsRefusedQuotingTheExpectedShape() {
        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, "Sending it back, the list is stale."))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo("contract_unmet"))
                .hasMessageContaining("`Rules checked:` then `| rule |")
                .hasMessageContaining("`Findings:` then `| id | severity |");
        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT))
                .hasMessageContaining("no comment posted since it last entered Review");
    }

    @Test
    void aFindingWhoseWhereIsACaptureIsAccepted() {
        String capture = FINDINGS.replace("src/List.tsx:42", "laptop-1512x860.png");

        assertThatCode(() -> sendBack(ON, ai(), ActorKind.AGENT, RULES + capture)).doesNotThrowAnyException();
    }

    @Test
    void aSendBackWithoutSeverityIsRefusedAndOneWithItIsNot() {
        assertThatThrownBy(() -> ON.requireSeverity(ActorKind.AGENT, ai(), Status.TODO, null))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo("contract_unmet"))
                .hasMessageContaining("`reviewReturn.severity` is required");
        assertThatThrownBy(() -> ON.requireSeverity(ActorKind.AGENT, ai(), Status.TODO, "  "))
                .hasMessageContaining("P0 or P1");
        assertThatCode(() -> ON.requireSeverity(ActorKind.AGENT, ai(), Status.TODO, "P1")).doesNotThrowAnyException();
    }

    @Test
    void aTouchesUiSendBackNamesACapturePerViewport() {
        Card ui = card(Executor.AI, Category.FEATURE, List.of(Signal.TOUCHES_UI));

        assertThatThrownBy(
                () -> sendBack(ON, ui, ActorKind.AGENT, RULES + FINDINGS + "\nScreens: laptop-1512x860.png\n"))
                .hasMessageContaining("a capture for 390x844").hasMessageNotContaining("a capture for 1512x860");
        assertThatThrownBy(() -> sendBack(ON, ui, ActorKind.AGENT, RULES + FINDINGS))
                .hasMessageContaining("a capture for 1512x860; a capture for 390x844");
        assertThatCode(() -> sendBack(ON, ui, ActorKind.AGENT,
                RULES + FINDINGS + "\nScreens: laptop-1512x860.png, phone-390x844.png\n")).doesNotThrowAnyException();
    }

    @Test
    void theLastCommentWithTheTableDecides() {
        assertThatCode(
                () -> sendBack(ON, ai(), ActorKind.AGENT, "Rules checked:\n| a | pass | b |\n", RULES + FINDINGS))
                .doesNotThrowAnyException();
    }

    @Test
    void aPersonAnEpicAWallAndTheSettingOffAreNeverRefused() {
        assertThatCode(() -> sendBack(ON, ai(), ActorKind.PERSON, "no table")).doesNotThrowAnyException();
        assertThatCode(() -> sendBack(ON, card(Executor.AI, Category.EPIC, List.of()), ActorKind.AGENT, "no table"))
                .doesNotThrowAnyException();
        assertThatCode(() -> sendBack(ON, card(Executor.HUMAN, Category.FEATURE, List.of()), ActorKind.AGENT,
                "no table")).doesNotThrowAnyException();
        assertThatCode(() -> sendBack(ExhaustiveReview.OFF, ai(), ActorKind.AGENT, "no table"))
                .doesNotThrowAnyException();
        assertThatCode(() -> ExhaustiveReview.OFF.requireSeverity(ActorKind.AGENT, ai(), Status.TODO, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> ON.requireSeverity(ActorKind.PERSON, ai(), Status.TODO, null)).doesNotThrowAnyException();
    }

    @Test
    void aMoveThatIsNoSendBackIsNotGated() {
        assertThatCode(() -> ON.requireSendBack(ActorKind.AGENT, ai(), Status.DEPLOY, () -> List.of()))
                .doesNotThrowAnyException();
    }

    @Test
    void aFindingWithoutARemediationRowIsRefusedNamingItAlongsideEveryOtherGap() {
        String twoFindings = RULES + FINDINGS.replace("| F1 | P1 | stale | src/List.tsx:42 | stale title, AC2 | 90 |\n",
                "| F1 | P1 | stale | src/List.tsx:42 | stale title, AC2 | 90 |\n"
                        + "| F2 | P0 | race | src/Api.ts:9 | a race | 90 |\n| F3 | P1 | leak | src/Ui.ts:3 | a leak | 85 |\n");

        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, twoFindings))
                .isInstanceOfSatisfying(OfficiumException.class, ex -> {
                    assertThat(ex.code()).isEqualTo("contract_unmet");
                    assertThat(ex.httpStatus()).isEqualTo(409);
                    assertThat(ex.getMessage()).contains("no `Remediation plan:` row for F2, F3")
                            .doesNotContain("for F1");
                });
        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, RULES.replace("| AC1 | pass | x |\n", "")
                + twoFindings.substring(RULES.length())))
                .hasMessageContaining("no `Rules checked:` row for AC1; no `Remediation plan:` row for F2, F3");
    }

    @Test
    void noPlanTableAtAllNamesEveryFindingAndAnAbsentFindingsTableAddsNoPlanComplaint() {
        String noPlan = FINDINGS.substring(0, FINDINGS.indexOf("\nRemediation plan:"));

        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, RULES + noPlan))
                .hasMessageContaining("no `Remediation plan:` row for F1");
        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, RULES))
                .hasMessageContaining("no readable `Findings:` table")
                .hasMessageNotContaining("Remediation plan:` row");
    }

    @Test
    void aRowNamingSeveralFindingsAndTheSettingOffAreAccepted() {
        String shared = RULES + FINDINGS.replace("| F1 | refresh", "| F1, F2 | refresh").replace(
                "| F1 | P1 | stale | src/List.tsx:42 | stale title, AC2 | 90 |\n",
                "| F1 | P1 | stale | src/List.tsx:42 | stale title, AC2 | 90 |\n| F2 | P1 | x | src/A.ts:1 | y | 90 |\n");

        assertThatCode(() -> sendBack(ON, ai(), ActorKind.AGENT, shared)).doesNotThrowAnyException();
        assertThatCode(() -> sendBack(ExhaustiveReview.OFF, ai(), ActorKind.AGENT,
                RULES + FINDINGS.substring(0, FINDINGS.indexOf("\nRemediation plan:")))).doesNotThrowAnyException();
    }

    @Test
    void theRemediationRowsMayBeInAnyCommentOfTheWindowTheSendBacksSummaryIncluded() {
        String review = RULES + FINDINGS.substring(0, FINDINGS.indexOf("\nRemediation plan:"));

        assertThatCode(() -> sendBack(ON, ai(), ActorKind.AGENT, review, "Sent back, summary only." + PLAN_ROWS))
                .doesNotThrowAnyException();
        assertThatCode(() -> sendBack(ON, ai(), ActorKind.AGENT, PLAN_ROWS, review)).doesNotThrowAnyException();
        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, review, "Sent back, summary only."))
                .hasMessageContaining("no `Remediation plan:` row for F1");
    }
    // card://JAVA-2848: viewport labels cannot turn one capture into two pieces of evidence.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("com.javadaba.contexts.officium.domain.CaptureReferenceFixtures#duplicates")
    void oneCaptureCannotProveBothViewports(String screens) {
        Card ui = card(Executor.AI, Category.FEATURE, List.of(Signal.TOUCHES_UI));

        assertThatThrownBy(() -> sendBack(ON, ui, ActorKind.AGENT, RULES + FINDINGS + "\nScreens: " + screens + "\n"))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> {
                            assertThat(ex.code()).isEqualTo("contract_unmet");
                            assertThat(ex.httpStatus()).isEqualTo(409);
                        })
                .hasMessageContaining("distinct captures for 1512x860 and 390x844");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("com.javadaba.contexts.officium.domain.CaptureReferenceFixtures#distinct")
    void separateCaptureReferencesProveBothViewports(String screens) {
        Card ui = card(Executor.AI, Category.FEATURE, List.of(Signal.TOUCHES_UI));
        assertThatCode(() -> sendBack(ON, ui, ActorKind.AGENT, RULES + FINDINGS + "\nScreens: " + screens + "\n"))
                .doesNotThrowAnyException();
    }

    // card://JAVA-2848: labels alone are not capture references, even when formatted as code.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("com.javadaba.contexts.officium.domain.CaptureReferenceFixtures#labels")
    void viewportLabelsWithoutCapturesAreRefused(String screens) {
        Card ui = card(Executor.AI, Category.FEATURE, List.of(Signal.TOUCHES_UI));
        assertThatThrownBy(() -> sendBack(ON, ui, ActorKind.AGENT, RULES + FINDINGS + "\nScreens: " + screens + "\n"))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo("contract_unmet"))
                .hasMessageContaining("a capture for 1512x860", "a capture for 390x844");
    }

    @ParameterizedTest
    @ValueSource(strings = {"refresh on every mutation", "\"shows the new title\"", "`pnpm test`"})
    void anIncompletePlanNamesTheFindingAndCanonicalHeader(String instruction) {
        String incomplete = RULES + FINDINGS.replace(instruction, "   ");

        assertThatThrownBy(() -> sendBack(ON, ai(), ActorKind.AGENT, incomplete))
                .hasMessageContaining("F1")
                .hasMessageContaining("incomplete")
                .hasMessageContaining("| finding | fix | test (red then green) | check |");
        assertThatCode(() -> sendBack(ExhaustiveReview.OFF, ai(), ActorKind.AGENT, incomplete))
                .doesNotThrowAnyException();
    }

}
