package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2964: each review keyed by the builder and reviewer pair that produced it. */
class AssignmentReportTest {

    private static final UUID PROJECT = UUID.randomUUID();
    private static final Actor AGENT = Actor.agent(UUID.randomUUID(), "Claude Code (t)");
    private static final Instant T0 = Instant.parse("2026-10-10T00:00:00Z");
    private static final String CC_CODEX = "claude-code/claude-sonnet-5-5 -> codex/gpt-5";
    private static final String CODEX_CODEX = "codex/gpt-5 -> codex/gpt-5";
    private static final ModelPrices NO_PRICES = new ModelPrices(List.of());

    private final List<PhaseRun> runs = new ArrayList<>();
    private final List<ReviewOutcome> outcomes = new ArrayList<>();
    private final List<CardTimeEntry> time = new ArrayList<>();
    private final List<EscapedDefect> defects = new ArrayList<>();
    private final Map<UUID, Instant> approvals = new HashMap<>();

    private static Instant at(int minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private void build(UUID card, int minute, String provider, String model) {
        runs.add(new PhaseRun(UUID.randomUUID(), PROJECT, card, at(minute), ActorKind.AGENT, Status.DOING,
                Status.REVIEW, Category.FEATURE, "p", "backend-developer", model, "medium", null, null, null, null,
                null, null, null, null, null, provider));
    }

    private void review(UUID card, int minute, ReviewOutcome.Verdict verdict, String provider, String model) {
        if (provider != null) {
            runs.add(new PhaseRun(UUID.randomUUID(), PROJECT, card, at(minute), ActorKind.AGENT, Status.REVIEW,
                    Status.DEPLOY, Category.FEATURE, "p", "code-reviewer", model, "medium", null, null, null, null,
                    null, null, null, null, null, provider));
        }
        outcomes.add(new ReviewOutcome(UUID.randomUUID(), PROJECT, card, at(minute), AGENT, "code-reviewer",
                Status.REVIEW, Status.DEPLOY, verdict, List.of(), Map.of(), null, null));
    }

    private CardTimeEntry entry(UUID card, int startMinute, double hours, TokenUsage tokens, String model) {
        CardTimeEntry e = new CardTimeEntry(UUID.randomUUID(), card, LocalDate.of(2026, 10, 10), hours, "w", null,
                null, at(startMinute + 1), TimeSource.AGENT_SESSION, TimeConcept.WORK, model, "medium", tokens,
                at(startMinute), at(startMinute + 1), null, null, "p", null, "loop", null, null);
        time.add(e);
        return e;
    }

    private CardTimeEntry entryOf(UUID card, Instant startedAt, double hours, TimeSource source, String kind,
            TokenUsage tokens) {
        CardTimeEntry e = new CardTimeEntry(UUID.randomUUID(), card, LocalDate.of(2026, 10, 10), hours, "w", null,
                null, at(1), source, TimeConcept.WORK, "gpt-5", "medium", tokens, startedAt, at(1), null, null, "p",
                null, kind, null, null);
        time.add(e);
        return e;
    }

    private AssignmentReport.View report() {
        return report(NO_PRICES);
    }

    private AssignmentReport.View report(ModelPrices prices) {
        return AssignmentReport.of(new ProfileTally.Input(Map.of(), runs, outcomes, List.of(), defects, time, T0,
                at(10_000), Set.of()), approvals, prices);
    }

    private static AssignmentReport.Group group(AssignmentReport.View view, String key) {
        return view.groups().stream().filter(g -> g.key().equals(key)).findFirst().orElseThrow();
    }

    private void approved(UUID card, int minute) {
        approvals.put(card, at(minute));
    }

    @Test
    void aCardBuiltByClaudeAndReviewedByCodexLandsApartFromOneBuiltAndReviewedByCodexUnderTheSameProfile() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        build(b, 2, "codex", "gpt-5");
        review(b, 6, ReviewOutcome.Verdict.SENT_BACK, "codex", "gpt-5");

        AssignmentReport.View view = report();

        assertThat(view.groups()).extracting(AssignmentReport.Group::key).containsExactly(CC_CODEX, CODEX_CODEX);
        AssignmentReport.Group mixed = group(view, CC_CODEX);
        assertThat(mixed.builderProvider()).isEqualTo("claude-code");
        assertThat(mixed.reviewerModel()).isEqualTo("gpt-5");
        assertThat(mixed.reviews()).isEqualTo(1);
        assertThat(mixed.firstTimePass()).isEqualTo(1);
        assertThat(group(view, CODEX_CODEX).firstTimePass()).isZero();
    }

    @Test
    void eachReviewIsCountedOnceAndThePerGroupSumsEqualReviewThroughputAndUsageCost() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.SENT_BACK, "codex", "gpt-5");
        build(a, 6, "claude-code", "claude-sonnet-5-5");
        review(a, 9, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        build(b, 2, "codex", "gpt-5");
        review(b, 7, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        UUID c = UUID.randomUUID();
        review(c, 8, ReviewOutcome.Verdict.APPROVED, null, null);
        approved(a, 10);
        approved(b, 8);
        entry(a, 0, 1.0, new TokenUsage(10, 0, 0, 5), "gpt-5");
        entry(b, 3, 0.5, null, "gpt-5");
        entry(c, 20, 0.25, null, "gpt-5");
        defects.add(new EscapedDefect(UUID.randomUUID(), PROJECT, a, UUID.randomUUID(), "JAVA-9", at(50), AGENT,
                EscapedPhase.REVIEW, QualityDimension.ARCHITECTURE, List.of()));

        AssignmentReport.View view = report();
        ReviewThroughput project = ReviewThroughput.of(outcomes, List.of(), time, T0, at(10_000));

        assertThat(view.groups().stream().mapToInt(AssignmentReport.Group::reviews).sum()).isEqualTo(4);
        assertThat(view.groups().stream().mapToInt(AssignmentReport.Group::firstTime).sum()).isEqualTo(3);
        assertThat(view.groups().stream().mapToInt(AssignmentReport.Group::approvals).sum()).isEqualTo(2);
        assertThat(view.groups().stream().mapToDouble(AssignmentReport.Group::loopAgentHours).sum())
                .isCloseTo(project.loopAgentHours(), org.assertj.core.data.Offset.offset(1e-9));
        for (int round = 0; round < 3; round++) {
            int i = round;
            assertThat(view.groups().stream().mapToInt(g -> g.rounds().get(i).reviews()).sum())
                    .isEqualTo(project.rounds().get(i).reviews());
            assertThat(view.groups().stream().mapToInt(g -> g.rounds().get(i).approvals()).sum())
                    .isEqualTo(project.rounds().get(i).approvals());
            assertThat(view.groups().stream().mapToInt(g -> g.rounds().get(i).sendBacks()).sum())
                    .isEqualTo(project.rounds().get(i).sendBacks());
        }
        assertThat(view.groups().stream().mapToInt(AssignmentReport.Group::unpricedRows).sum())
                .isEqualTo(UsageCost.of(time, NO_PRICES).unpricedRows());
        assertThat(view.groups().stream().mapToInt(AssignmentReport.Group::escapedDefects).sum()).isEqualTo(1);
    }

    @Test
    void aReviewWithNoBuilderRunOrNoReviewerRunIsUnderUnknown() {
        UUID noBuilder = UUID.randomUUID();
        review(noBuilder, 5, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        UUID noReviewer = UUID.randomUUID();
        build(noReviewer, 1, "codex", "gpt-5");
        review(noReviewer, 6, ReviewOutcome.Verdict.APPROVED, null, null);

        AssignmentReport.View view = report();

        assertThat(view.groups()).singleElement().satisfies(g -> {
            assertThat(g.key()).isEqualTo(AssignmentReport.UNKNOWN);
            assertThat(g.reviews()).isEqualTo(2);
            assertThat(g.builderProvider()).isNull();
        });
    }

    @Test
    void anApprovalGoesToThePairOfTheApprovingReviewAndACardApprovedWithNoReviewOutcomeGoesToUnknown() {
        UUID a = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.SENT_BACK, "codex", "gpt-5");
        build(a, 6, "codex", "gpt-5");
        review(a, 9, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        approved(a, 10);
        approved(UUID.randomUUID(), 11);

        AssignmentReport.View view = report();

        assertThat(group(view, CODEX_CODEX).approvals()).isEqualTo(1);
        assertThat(group(view, AssignmentReport.UNKNOWN).approvals()).isEqualTo(1);
        assertThat(group(view, CC_CODEX).approvals()).isZero();
    }

    @Test
    void anEntryGoesToTheReviewThatClosesItsRoundAndAnEntryAfterTheLastReviewGoesToUnknown() {
        UUID a = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.SENT_BACK, "codex", "gpt-5");
        build(a, 6, "codex", "gpt-5");
        review(a, 9, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        entry(a, 2, 1.0, null, "gpt-5");
        entry(a, 7, 2.0, null, "gpt-5");
        entry(a, 30, 4.0, null, "gpt-5");

        AssignmentReport.View view = report();

        assertThat(group(view, CC_CODEX).loopAgentHours()).isEqualTo(1.0);
        assertThat(group(view, CODEX_CODEX).loopAgentHours()).isEqualTo(2.0);
        assertThat(group(view, AssignmentReport.UNKNOWN).loopAgentHours()).isEqualTo(4.0);
        approved(a, 10);
        assertThat(group(report(), CODEX_CODEX).approvalsPerSlotHour()).isEqualTo(0.5);
        assertThat(group(report(), CC_CODEX).approvalsPerSlotHour()).isZero();
    }

    @Test
    void anEscapedDefectGoesToThePairThatApprovedItsOriginCardEvenWhenThatApprovalWasInAnEarlierPeriod() {
        UUID a = UUID.randomUUID();
        build(a, -200, "claude-code", "claude-sonnet-5-5");
        review(a, -100, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        defects.add(new EscapedDefect(UUID.randomUUID(), PROJECT, a, UUID.randomUUID(), "JAVA-9", at(50), AGENT,
                EscapedPhase.REVIEW, QualityDimension.ARCHITECTURE, List.of()));

        AssignmentReport.View view = report();

        assertThat(view.groups()).singleElement().satisfies(g -> {
            assertThat(g.key()).isEqualTo(CC_CODEX);
            assertThat(g.escapedDefects()).isEqualTo(1);
            assertThat(g.reviews()).isZero();
        });
    }

    @Test
    void anUnpricedModelIsNamedAndItsRowsCountedAndAGroupWithNothingPricedHasUsdNull() {
        UUID a = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        entry(a, 2, 1.0, new TokenUsage(10, 0, 0, 5), "gpt-5");

        AssignmentReport.Group g = group(report(), CC_CODEX);

        assertThat(g.usd()).isNull();
        assertThat(g.unpricedRows()).isEqualTo(1);
        assertThat(g.unpricedModels()).containsExactly("gpt-5");
        assertThat(g.tokenCoverage().agentHoursWithTokens()).isEqualTo(1.0);
        assertThat(g.tokenCoverage().hoursShare()).isEqualTo(1.0);
    }

    @Test
    void aPeriodWithNoReviewAnswersItsTimeAndApprovalsUnderUnknownNeverAnError() {
        UUID a = UUID.randomUUID();
        entry(a, 2, 1.5, null, "gpt-5");
        approved(a, 10);

        AssignmentReport.View view = report();

        assertThat(view.groups()).singleElement().satisfies(g -> {
            assertThat(g.key()).isEqualTo(AssignmentReport.UNKNOWN);
            assertThat(g.reviews()).isZero();
            assertThat(g.approvals()).isEqualTo(1);
            assertThat(g.loopAgentHours()).isEqualTo(1.5);
        });
    }

    private static final ModelPrices PRICED = new ModelPrices(List.of(
            new ModelPrice("gpt-5", LocalDate.of(2026, 1, 1), 4, 5, 8, 0.2, 20, "test", LocalDate.of(2026, 10, 3))));

    @Test
    void theUsdOfEveryGroupSumsToTheProjectWideUsd() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        build(b, 2, "codex", "gpt-5");
        review(b, 7, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        entry(a, 0, 1.0, new TokenUsage(1_000_000, 0, 0, 500_000), "gpt-5");
        entry(b, 3, 0.5, new TokenUsage(2_000_000, 0, 0, 0), "gpt-5");
        entry(UUID.randomUUID(), 20, 0.25, new TokenUsage(300_000, 0, 0, 100_000), "gpt-5");

        AssignmentReport.View view = report(PRICED);

        double project = UsageCost.of(time, PRICED).usd();
        assertThat(project).isGreaterThan(0);
        assertThat(view.groups().stream().filter(g -> g.usd() != null).count()).isEqualTo(3);
        assertThat(view.groups().stream().mapToDouble(g -> g.usd() == null ? 0 : g.usd()).sum())
                .isCloseTo(project, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(group(view, CC_CODEX).usd()).isGreaterThan(0);
    }

    @Test
    void aGroupWithNoLoopHoursHasNoApprovalsPerSlotHourAndOnlyLoopAgentSessionsCountAsLoopHours() {
        UUID a = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        approved(a, 6);
        entryOf(a, at(2), 1.0, TimeSource.MANUAL, null, new TokenUsage(10, 0, 0, 5));
        entryOf(a, at(3), 2.0, TimeSource.AGENT_SESSION, "interactive", new TokenUsage(10, 0, 0, 5));

        AssignmentReport.Group g = group(report(), CC_CODEX);

        assertThat(g.loopAgentHours()).isZero();
        assertThat(g.approvalsPerSlotHour()).isNull();
        assertThat(g.tokenCoverage().agentHours()).isEqualTo(2.0);
        assertThat(g.tokenCoverage().agentHoursWithTokens()).isEqualTo(2.0);
    }

    @Test
    void anEntryWithNoStartFallsBackToItsCreationInstantAndADefectBeforeTheApprovalIsUnknown() {
        UUID a = UUID.randomUUID();
        build(a, 1, "claude-code", "claude-sonnet-5-5");
        review(a, 5, ReviewOutcome.Verdict.SENT_BACK, "codex", "gpt-5");
        build(a, 6, "codex", "gpt-5");
        review(a, 9, ReviewOutcome.Verdict.APPROVED, "codex", "gpt-5");
        entryOf(a, null, 1.0, TimeSource.AGENT_SESSION, "loop", null);
        defects.add(new EscapedDefect(UUID.randomUUID(), PROJECT, a, UUID.randomUUID(), "JAVA-9", at(7), AGENT,
                EscapedPhase.REVIEW, QualityDimension.ARCHITECTURE, List.of()));

        AssignmentReport.View view = report();

        assertThat(group(view, CC_CODEX).loopAgentHours()).isEqualTo(1.0);
        assertThat(group(view, AssignmentReport.UNKNOWN).escapedDefects()).isEqualTo(1);
    }
}
