package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2193: the phase runs of a period grouped by a dimension of their execution point. */
class ExecutionPointReportTest {

    private static final UUID PROJECT = UUID.randomUUID();
    private static final Actor AGENT = Actor.agent(UUID.randomUUID(), "Claude Code (t)");
    private static final Instant T0 = Instant.parse("2026-10-10T10:00:00Z");

    private final List<PhaseRun> runs = new ArrayList<>();
    private final List<ReviewOutcome> outcomes = new ArrayList<>();

    private static Instant at(int minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private UUID run(int minute, String point, String model, String executedModel, String effort,
            String executedEffort) {
        UUID card = UUID.randomUUID();
        runs.add(new PhaseRun(UUID.randomUUID(), PROJECT, card, at(minute), ActorKind.AGENT, Status.DOING,
                Status.REVIEW, Category.FEATURE, null, "backend-developer", model, effort, point, "a,b", "write",
                "wf@1", "abc123", "rel-1", executedModel, executedEffort, null, null));
        return card;
    }

    private void review(UUID card, int minute, ReviewOutcome.Verdict verdict) {
        outcomes.add(new ReviewOutcome(UUID.randomUUID(), PROJECT, card, at(minute), AGENT, "code-reviewer",
                Status.REVIEW, Status.DEPLOY, verdict, List.of(), Map.of(), null, null));
    }

    private ExecutionPointReport.View report(String groupBy) {
        return ExecutionPointReport.of(new ProfileTally.Input(Map.of(), runs, outcomes, List.of(), List.of(),
                List.of(), T0, at(10_000), Set.of()), groupBy);
    }

    @Test
    void runsOfTheSamePointAreOneGroupAndADifferentPointIsAnother() {
        run(1, "p1", "claude-sonnet-5-5", null, "medium", null);
        run(2, "p1", "claude-sonnet-5-5", null, "medium", null);
        run(3, "p2", "claude-opus-5-5", null, "high", null);

        ExecutionPointReport.View view = report("point");

        assertThat(view.groups()).extracting(ExecutionPointReport.Group::key).containsExactly("p1", "p2");
        assertThat(view.groups().get(0).runs()).isEqualTo(2);
        assertThat(view.groups().get(0).fields()).containsEntry("model", "claude-sonnet-5-5")
                .containsEntry("mods", "a,b").containsEntry("harness", "abc123");
    }

    @Test
    void anExecutedModelOrEffortThatDiffersFromTheConfiguredOneIsCountedAsAMismatch() {
        run(1, "p1", "claude-opus-5-5", "claude-sonnet-5-5", "high", "medium");
        run(2, "p1", "claude-opus-5-5", "claude-opus-5-5", "high", "high");
        run(3, "p1", "claude-opus-5-5", null, "high", null);

        ExecutionPointReport.Group group = report("point").groups().get(0);

        assertThat(group.runs()).isEqualTo(3);
        assertThat(group.mismatches()).isEqualTo(1);
        assertThat(group.executedUnknown()).isEqualTo(1);
    }

    @Test
    void aRowWrittenBeforeThePointExistedIsKeptUnderUnknownNotDropped() {
        run(1, null, "claude-sonnet-5-5", null, "medium", null);

        ExecutionPointReport.View view = report("point");

        assertThat(view.groups()).singleElement().satisfies(group -> {
            assertThat(group.key()).isEqualTo(ExecutionPointReport.UNKNOWN);
            assertThat(group.runs()).isEqualTo(1);
        });
    }

    @Test
    void theReviewsOfAGroupAreCountedWithTheirFirstTimePass() {
        UUID passed = run(1, "p1", "claude-sonnet-5-5", null, "medium", null);
        UUID sentBack = run(2, "p1", "claude-sonnet-5-5", null, "medium", null);
        review(passed, 5, ReviewOutcome.Verdict.APPROVED);
        review(sentBack, 6, ReviewOutcome.Verdict.SENT_BACK);
        review(sentBack, 9, ReviewOutcome.Verdict.APPROVED);

        ExecutionPointReport.Group group = report("point").groups().get(0);

        assertThat(group.reviewed()).isEqualTo(3);
        assertThat(group.firstTime()).isEqualTo(2);
        assertThat(group.firstTimePass()).isEqualTo(1);
    }

    @Test
    void groupingByModelPutsEveryRunUnderItsModel() {
        run(1, "p1", "claude-sonnet-5-5", null, "medium", null);
        run(2, "p2", "claude-sonnet-5-5", null, "high", null);
        run(3, "p3", "claude-opus-5-5", null, "high", null);

        assertThat(report("model").groups()).extracting(ExecutionPointReport.Group::key,
                ExecutionPointReport.Group::runs).containsExactly(
                        org.assertj.core.api.Assertions.tuple("claude-opus-5-5", 1),
                        org.assertj.core.api.Assertions.tuple("claude-sonnet-5-5", 2));
    }

    private UUID runBy(int minute, String provider, String model, String effort, String profile, Status from) {
        UUID card = UUID.randomUUID();
        runOn(card, minute, provider, model, effort, profile, from, ActorKind.AGENT);
        return card;
    }

    private void runOn(UUID card, int minute, String provider, String model, String effort, String profile,
            Status from, ActorKind kind) {
        runs.add(new PhaseRun(UUID.randomUUID(), PROJECT, card, at(minute), kind, from, Status.REVIEW,
                Category.FEATURE, profile, "role", model, effort, provider));
    }

    private ReviewOutcome reviewAt(UUID card, int minute, ReviewOutcome.Verdict verdict) {
        ReviewOutcome outcome = new ReviewOutcome(UUID.randomUUID(), PROJECT, card, at(minute), AGENT,
                "code-reviewer", Status.REVIEW, Status.DEPLOY, verdict, List.of(), Map.of(), null, null);
        outcomes.add(outcome);
        return outcome;
    }

    @Test
    void groupingByBuilderLaysAReviewOnTheCardsLastActionRunNotOnTheReviewersProfile() {
        UUID card = runBy(1, "claude-code", "claude-opus-5-5", "high", "claude-max", Status.DOING);
        runOn(card, 5, "codex", "gpt-6.2-astra", "high", "codex-eco", Status.REVIEW, ActorKind.AGENT);
        reviewAt(card, 5, ReviewOutcome.Verdict.SENT_BACK);

        ExecutionPointReport.View view = report("builder");

        assertThat(view.groups()).singleElement().satisfies(group -> {
            assertThat(group.key()).isEqualTo("claude-code/claude-opus-5-5/high/claude-max");
            assertThat(group.fields()).containsEntry("provider", "claude-code").containsEntry("profile", "claude-max");
            assertThat(group.reviewed()).isEqualTo(1);
            assertThat(group.firstTimePass()).isZero();
        });
    }

    @Test
    void aReviewWithNoPriorActionRunIsUnderBuilderUnknown() {
        UUID card = UUID.randomUUID();
        runOn(card, 1, "claude-code", "claude-sonnet-5-5", "medium", null, Status.REFINE, ActorKind.AGENT);
        reviewAt(card, 5, ReviewOutcome.Verdict.APPROVED);

        assertThat(report("builder").groups()).singleElement().satisfies(group -> {
            assertThat(group.key()).isEqualTo(ExecutionPointReport.UNKNOWN);
            assertThat(group.reviewed()).isEqualTo(1);
        });
    }

    @Test
    void groupingByReviewerLaysAReviewOnTheRunThatLeftReview() {
        UUID card = runBy(1, "claude-code", "claude-opus-5-5", "high", "claude-max", Status.DOING);
        runOn(card, 5, "codex", "gpt-6.2-astra", "low", "codex-eco", Status.REVIEW, ActorKind.AGENT);
        reviewAt(card, 5, ReviewOutcome.Verdict.APPROVED);

        assertThat(report("reviewer").groups()).singleElement().satisfies(group -> {
            assertThat(group.key()).isEqualTo("codex/gpt-6.2-astra/low/codex-eco");
            assertThat(group.reviewed()).isEqualTo(1);
            assertThat(group.firstTimePass()).isEqualTo(1);
        });
    }

    @Test
    void theProfileBlockAndTheExecutionPointsAgreeOnFirstTimePass() {
        UUID early = runBy(1, "claude-code", "claude-sonnet-5-5", "medium", null, Status.DOING);
        reviewAt(early, -30, ReviewOutcome.Verdict.SENT_BACK);
        reviewAt(early, 5, ReviewOutcome.Verdict.APPROVED);
        UUID fresh = runBy(2, "claude-code", "claude-sonnet-5-5", "medium", null, Status.DOING);
        reviewAt(fresh, 6, ReviewOutcome.Verdict.APPROVED);
        ProfileTally.Input in = new ProfileTally.Input(Map.of(), runs, outcomes, List.of(), List.of(), List.of(),
                T0, at(10_000), Set.of());

        ProfileTally.Row profile = ProfileTally.of(in, ProfileRecommendationSettings.DEFAULTS).byProfile().get(0);
        ExecutionPointReport.Group point = ExecutionPointReport.of(in, "phase").groups().stream()
                .filter(g -> "doing".equals(g.key())).findFirst().orElseThrow();

        assertThat(point.firstTime()).isEqualTo(profile.firstTime()).isEqualTo(1);
        assertThat(point.firstTimePass()).isEqualTo(profile.passedFirstTime()).isEqualTo(1);
    }

    @Test
    void anUnknownDimensionIsRefused() {
        assertThatThrownBy(() -> report("nonsense")).isInstanceOf(OfficiumException.class);
    }
}
