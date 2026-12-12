package com.javadaba.contexts.officium.domain.routing;

import com.javadaba.contexts.officium.domain.routing.CellDemand.Complexity;
import com.javadaba.contexts.officium.domain.routing.CellDemand.Requirements;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile.Change;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile.Status;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.javadaba.contexts.officium.domain.routing.RouterTest.FULL;
import static com.javadaba.contexts.officium.domain.routing.RouterTest.cell;
import static com.javadaba.contexts.officium.domain.routing.RouterTest.model;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2608: SemVer lockfiles derived from what changed, their lifecycle, the SLAs and the breaker. */
class LockfileAndSlaTest {

    private static final CellDemand A = cell(0.5, Complexity.MEDIUM, Requirements.NONE);
    private static final CellDemand B = new CellDemand("tech-lead::*", 30_000, 3_000, CellDemand.Latency.BACKGROUND,
            new CellDemand.Weights(0.3, 0.2, 0.5), Requirements.NONE, 0.5, Complexity.HIGH);
    private static final ModelProfile X1 = model("x1", "x", 0.90, 300, 80, 3, 15, 0, FULL);
    private static final ModelProfile X2 = model("x2", "x", 0.85, 300, 80, 2, 10, 0, FULL);
    private static final ModelProfile Y1 = model("y1", "y", 0.80, 300, 80, 1, 5, 0, FULL);

    private static LockfileCompiler.Compiled compile(List<CellDemand> cells, List<ModelProfile> models,
            RoutingLockfile parent, Map<String, Hysteresis.State> states) {
        return LockfileCompiler.compile(RoutingProfile.QUALITY, cells, models, Calibration.NONE, parent, null, states,
                Hysteresis.DEFAULT);
    }

    @Test
    void theFirstCompileIsOnePointZeroACandidateWithAPrimaryAndTwoCrossProviderFallbacks() {
        RoutingLockfile lock = compile(List.of(A, B), List.of(X1, X2, Y1), null, Map.of()).lockfile();
        assertThat(lock.ref()).isEqualTo("quality@1.0.0");
        assertThat(lock.status()).isEqualTo(Status.CANDIDATE);
        assertThat(lock.cells().get(A.key()).primary()).isEqualTo("x1");
        assertThat(lock.cells().get(A.key()).fallbacks()).containsExactly("y1", "x2");
        assertThat(lock.matrixHash()).startsWith("sha256:");
    }

    @Test
    void theVersionIsDerivedFromWhatChanged() {
        var first = compile(List.of(A, B), List.of(X1, X2, Y1), null, Map.of());
        RoutingLockfile parent = first.lockfile();

        assertThat(compile(List.of(A, B), List.of(X1, X2, Y1), parent, first.states()).change())
                .as("nothing changed").isEqualTo(Change.NONE);
        assertThat(compile(List.of(A, B), List.of(X1, Y1), parent, first.states()).lockfile().version().toString())
                .as("a fallback chain changed").isEqualTo("1.0.1");
        CellDemand stricter = cell(0.6, Complexity.MEDIUM, Requirements.NONE);
        assertThat(compile(List.of(stricter, B), List.of(X1, X2, Y1), parent, first.states()).lockfile().version()
                .toString()).as("a quality floor changed").isEqualTo("2.0.0");
        var noX1 = compile(List.of(A, B), List.of(X2, Y1), parent, first.states());
        assertThat(noX1.lockfile().version().toString()).as("the primary left the registry").isEqualTo("1.1.0");
    }

    @Test
    void aBetterChallengerTakesTheCellOnlyAfterThreeCompilesInARow() {
        var first = compile(List.of(A), List.of(X2, Y1), null, Map.of());
        assertThat(first.lockfile().cells().get(A.key()).primary()).isEqualTo("x2");
        ModelProfile better = model("z1", "z", 0.99, 300, 80, 3, 15, 0, FULL);
        var states = first.states();
        RoutingLockfile parent = first.lockfile();
        for (int cycle = 1; cycle <= 3; cycle++) {
            var next = compile(List.of(A), List.of(X2, Y1, better), parent, states);
            states = next.states();
            assertThat(next.lockfile().cells().get(A.key()).primary()).isEqualTo(cycle < 3 ? "x2" : "z1");
        }
    }

    @Test
    void theHashesDoNotDependOnTheOrderOfTheInput() {
        String one = compile(List.of(A, B), List.of(X1, X2, Y1), null, Map.of()).lockfile().matrixHash();
        String two = compile(List.of(B, A), List.of(Y1, X2, X1), null, Map.of()).lockfile().matrixHash();
        assertThat(one).isEqualTo(two);
    }

    @Test
    void aLockfileThatRoutesToAProvisionalModelNeverLeavesCandidate() {
        ModelProfile provisional = new ModelProfile("p", "x", 0.9, 0.9, 0.9, 300, 80, 1, 5, 0, FULL, true);
        RoutingLockfile lock = compile(List.of(A), List.of(provisional, Y1), null, Map.of()).lockfile();
        assertThat(lock.promotable()).isFalse();
        assertThatThrownBy(() -> lock.moveTo(Status.CANARY)).hasMessageContaining("provisional");

        RoutingLockfile measured = compile(List.of(A), List.of(X1, Y1), null, Map.of()).lockfile();
        RoutingLockfile active = measured.moveTo(Status.CANARY).moveTo(Status.ACTIVE);
        assertThat(active.moveTo(Status.ARCHIVED).status()).isEqualTo(Status.ARCHIVED);
        assertThatThrownBy(() -> measured.moveTo(Status.ACTIVE)).as("no skipping the canary")
                .isInstanceOf(IllegalStateException.class);
    }

    private static List<TaskOutcome> tasks(String cell, int total, int passed, boolean override) {
        List<TaskOutcome> out = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            out.add(new TaskOutcome("eco@1.1.0", "sha256:x", cell, "x1", override ? "local" : "x1", override,
                    1.0, 1000 + i, i < passed, false));
        }
        return out;
    }

    @Test
    void theBreakerRollsBackAtAThreePointOnePercentDropAndNotAtTwoPointNine() {
        List<TaskOutcome> parent = tasks(A.key(), 1000, 1000, false);

        RoutingSla.Verdict rollback = RoutingSla.breaker(tasks(A.key(), 1000, 969, false), parent, 1000, 0.03);
        RoutingSla.Verdict hold = RoutingSla.breaker(tasks(A.key(), 1000, 971, false), parent, 1000, 0.03);
        RoutingSla.Verdict tooFew = RoutingSla.breaker(tasks(A.key(), 999, 500, false), parent, 1000, 0.03);

        assertThat(rollback.rollback()).isTrue();
        assertThat(rollback.regressingCells()).containsOnlyKeys(A.key());
        assertThat(hold.rollback()).isFalse();
        assertThat(tooFew.rollback()).as("a window not yet full decides nothing").isFalse();
    }

    @Test
    void thePenaltyLandsOnTheRegressingCellOnly() {
        List<TaskOutcome> parent = new ArrayList<>(tasks(A.key(), 100, 100, false));
        parent.addAll(tasks(B.key(), 100, 90, false));
        List<TaskOutcome> active = new ArrayList<>(tasks(A.key(), 100, 80, false));
        active.addAll(tasks(B.key(), 100, 90, false));

        RoutingSla.Verdict verdict = RoutingSla.breaker(active, parent, 200, 0.03);
        Calibration penalized = RoutingSla.penalize(Calibration.NONE, verdict, active);

        assertThat(verdict.regressingCells()).containsOnlyKeys(A.key());
        assertThat(penalized.observations()).containsOnlyKeys(Calibration.key(A.key(), "x1"));
    }

    @Test
    void overridesNeverCountTowardACanonicalSla() {
        List<TaskOutcome> parent = tasks(A.key(), 100, 100, false);
        List<TaskOutcome> active = new ArrayList<>(tasks(A.key(), 100, 100, false));
        active.addAll(tasks(A.key(), 100, 0, true));

        RoutingSla.Metrics metrics = RoutingSla.compare(active, parent);

        assertThat(metrics.tasks()).isEqualTo(100);
        assertThat(metrics.qualityRetention()).isEqualTo(1.0);
        assertThat(RoutingSla.breaker(active, parent, 100, 0.03).rollback()).isFalse();
    }

    @Test
    void theDifferentialMetricsFollowTheirDefinitions() {
        List<TaskOutcome> base = List.of(
                new TaskOutcome("q@1.0.0", "h", "c", "x1", "x1", false, 2.0, 1000, true, false),
                new TaskOutcome("q@1.0.0", "h", "c", "x1", "x1", false, 2.0, 2000, true, false));
        List<TaskOutcome> now = List.of(
                new TaskOutcome("e@1.0.0", "h", "c", "y1", "y1", false, 0.5, 500, true, false),
                new TaskOutcome("e@1.0.0", "h", "c", "y1", "y1", false, 0.5, 1000, false, true));

        RoutingSla.Metrics m = RoutingSla.compare(now, base);

        assertThat(m.costSavings()).isEqualTo(0.75);
        assertThat(m.qualityRetention()).isEqualTo(0.5);
        assertThat(m.p95Speedup()).isEqualTo(2.0);
        assertThat(m.escalationRate()).isEqualTo(0.5);
    }
}
