package com.javadaba.contexts.officium.domain.routing;

import org.junit.jupiter.api.RepeatedTest;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.PhaseRun;
import com.javadaba.contexts.officium.domain.ReviewOutcome;
import com.javadaba.contexts.officium.domain.Status;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static com.javadaba.contexts.officium.domain.routing.RouterTest.CELL;
import static com.javadaba.contexts.officium.domain.routing.RouterTest.FULL;
import static com.javadaba.contexts.officium.domain.routing.RouterTest.model;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** card://JAVA-2608: Bayesian calibration, hysteresis under noise, and the canary's deterministic share. */
class CalibrationAndHysteresisTest {

    private static final ModelProfile M = model("m", "a", 0.8, 300, 80, 2, 10, 0, FULL);

    @Test
    void ourRunsWeighNOverNPlusKAgainstThePrior() {
        assertThat(Calibration.NONE.quality(CELL, M)).isEqualTo(0.8, within(1e-12));
        Calibration fifty = new Calibration(50,
                Map.of(Calibration.key(CELL.key(), "m"), new Calibration.Observed(50, 25, 0)));
        assertThat(fifty.weight(50)).isEqualTo(0.5);
        assertThat(fifty.quality(CELL, M)).as("(1 - 0.5) * 0.8 + 0.5 * 0.5").isEqualTo(0.65, within(1e-12));
        Calibration many = new Calibration(50,
                Map.of(Calibration.key(CELL.key(), "m"), new Calibration.Observed(5000, 5000, 0)));
        assertThat(many.quality(CELL, M)).isGreaterThan(0.99);
        assertThat(fifty.penalized(CELL.key(), "m", 0.2).quality(CELL, M)).as("rate 0.5 - 0.2").isEqualTo(0.55,
                within(1e-12));
    }

    @Test
    void calibrationChangesWhatTheRouterPicks() {
        ModelProfile cheap = model("cheap", "a", 0.80, 300, 80, 0.1, 0.5, 0, FULL);
        ModelProfile dear = model("dear", "b", 0.78, 300, 80, 4, 20, 0, FULL);
        Calibration failing = new Calibration(50,
                Map.of(Calibration.key(CELL.key(), "cheap"), new Calibration.Observed(200, 40, 0)));

        assertThat(
                Router.route(CELL, RoutingProfile.QUALITY, List.of(cheap, dear)).primary().orElseThrow().model().id())
                .isEqualTo("cheap");
        assertThat(Router.route(CELL, RoutingProfile.QUALITY, List.of(cheap, dear), failing).primary().orElseThrow()
                .model().id()).isEqualTo("dear");
    }

    @Test
    void anOverrideRunCalibratesTheModelThatReallyRanNotTheTargetOne() {
        UUID card = UUID.randomUUID();
        Instant ran = Instant.parse("2026-11-20T10:00:00Z");
        PhaseRun override = new PhaseRun(UUID.randomUUID(), UUID.randomUUID(), card, ran, ActorKind.AGENT,
                Status.DOING, Status.REVIEW, Category.FEATURE, null, "core-implementer", "claude-sonnet-5-5", "medium",
                "point", "test-driven", "write", "wf@1", "abc123", "rel-1", "local-qwen", null, null, null);
        ReviewOutcome approved = new ReviewOutcome(UUID.randomUUID(), UUID.randomUUID(), card, ran.plusSeconds(300),
                Actor.agent(UUID.randomUUID(), "code-reviewer"), "code-reviewer", Status.REVIEW, Status.DEPLOY,
                ReviewOutcome.Verdict.APPROVED, List.of(), Map.of(), null, null);

        Calibration calibration = RoutingObservations.calibrate(List.of(override), List.of(approved), 50);

        assertThat(calibration.observations()).containsOnlyKeys(
                Calibration.key("core-implementer::*", "local-qwen"),
                Calibration.key("core-implementer::test-driven", "local-qwen"));
        assertThat(calibration.observations().get(Calibration.key("core-implementer::*", "local-qwen")))
                .isEqualTo(new Calibration.Observed(1, 1, 0));
    }

    @Test
    void aTaskRunOnAnOverrideIsAbsentFromTheCanonicalSlaWhileTheSameTaskCanonicalCounts() {
        TaskOutcome canonical = new TaskOutcome("quality@1.0.0", "sha256:x", CELL.key(), "claude-sonnet-5-5",
                "claude-sonnet-5-5", false, 1.0, 1000, true, false);
        TaskOutcome overridden = new TaskOutcome("quality@1.0.0", "sha256:x", CELL.key(), "claude-sonnet-5-5",
                "local-qwen", true, 0.0, 900, true, false);

        assertThat(RoutingSla.compare(List.of(overridden), List.of(canonical)).tasks()).isZero();
        assertThat(RoutingSla.compare(List.of(canonical), List.of(canonical)).tasks()).isEqualTo(1);
    }

    @RepeatedTest(40)
    void noiseBelowTheMarginOrAChallengerThatChangesNeverFlipsTheIncumbent() {
        Random random = new Random(System.nanoTime());
        Hysteresis h = Hysteresis.DEFAULT;
        Hysteresis.State state = Hysteresis.State.of("incumbent");
        for (int cycle = 0; cycle < 200; cycle++) {
            double incumbent = 1 + random.nextDouble();
            // either under the 7% margin, or a winner that changes before it can win three cycles running
            boolean underMargin = random.nextBoolean();
            String challenger = underMargin ? "c" : "c" + (cycle % 2);
            double best = underMargin ? incumbent * (1 + random.nextDouble() * 0.069) : incumbent * 1.5;
            state = h.step(state, challenger, best, incumbent);
            assertThat(state.incumbent()).isEqualTo("incumbent");
        }
    }

    @Test
    void aSustainedEightPercentLeadFlipsOnTheThirdCycleAndAMissStartsOver() {
        Hysteresis h = Hysteresis.DEFAULT;
        Hysteresis.State s = Hysteresis.State.of("old");
        s = h.step(s, "new", 1.08, 1.0);
        s = h.step(s, "new", 1.08, 1.0);
        assertThat(s.incumbent()).isEqualTo("old");
        s = h.step(s, "new", 1.0, 1.0);
        assertThat(s.streak()).as("a miss resets").isZero();
        s = h.step(s, "new", 1.08, 1.0);
        s = h.step(s, "new", 1.08, 1.0);
        s = h.step(s, "new", 1.08, 1.0);
        assertThat(s.incumbent()).isEqualTo("new");
        assertThat(h.step(Hysteresis.State.of("old"), "new", -0.9, -1.0).streak())
                .as("a negative utility uses the margin on its size").isEqualTo(1);
    }

    @Test
    void theCanaryDrawsAboutItsShareDeterministicallyAndOnlyUnderStandard() {
        List<UUID> cards = new ArrayList<>();
        Random random = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            cards.add(new UUID(random.nextLong(), random.nextLong()));
        }
        double drawn = Canary.DEFAULT.drawnAmong(cards, "action") / 20_000d;
        assertThat(drawn).isBetween(0.04, 0.06);
        UUID card = cards.getFirst();
        assertThat(Canary.unit(card, "action")).isEqualTo(Canary.unit(card, "action"));

        // Both on the frontier: the known model is better and cheaper, the fresh one faster. Standard picks the known.
        ModelProfile known = model("known", "a", 0.9, 200, 120, 0.1, 0.5, 0, FULL);
        ModelProfile fresh = model("fresh", "b", 0.85, 150, 150, 3, 15, 0, FULL);
        Calibration calibration = new Calibration(50,
                Map.of(Calibration.key(CELL.key(), "known"), new Calibration.Observed(10, 9, 0)));
        Router.Route route = Router.route(CELL, RoutingProfile.STANDARD, List.of(known, fresh), calibration);
        UUID always = cards.stream().filter(c -> Canary.unit(c, "action") < 0.05).findFirst().orElseThrow();
        Canary canary = Canary.DEFAULT;

        assertThat(route.primary().orElseThrow().model().id()).isEqualTo("known");
        var explored = canary.draw(always, "action", RoutingProfile.STANDARD, false, route, CELL, calibration);
        assertThat(explored.map(ModelProfile::id)).as("the frontier model never run in the cell").hasValue("fresh");
        assertThat(canary.draw(always, "action", RoutingProfile.ECO, false, route, CELL, calibration)).isEmpty();
        assertThat(canary.draw(always, "action", RoutingProfile.STANDARD, true, route, CELL, calibration))
                .as("never a critical cell").isEmpty();
    }
}
