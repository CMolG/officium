package com.javadaba.contexts.officium.domain.routing;

import com.javadaba.contexts.officium.domain.routing.CellDemand.Complexity;
import com.javadaba.contexts.officium.domain.routing.CellDemand.Latency;
import com.javadaba.contexts.officium.domain.routing.CellDemand.Requirements;
import com.javadaba.contexts.officium.domain.routing.CellDemand.Weights;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2607: the optimizer's invariants as properties over random registries, and each profile's rule. */
class RouterTest {

    static final ModelProfile.Capabilities FULL = new ModelProfile.Capabilities(true, true, 200_000, true);
    static final ModelProfile.Capabilities LOOSE = new ModelProfile.Capabilities(false, true, 200_000, false);

    static ModelProfile model(String id, String provider, double q, double ttft, double tps, double pIn, double pOut,
            double k, ModelProfile.Capabilities caps) {
        return new ModelProfile(id, provider, q, q, q, ttft, tps, pIn, pOut, k, caps, false);
    }

    static CellDemand cell(double qMin, Complexity complexity, Requirements requires) {
        return new CellDemand("core-implementer::test-driven", 40_000, 4_000, Latency.BACKGROUND,
                new Weights(0.6, 0.3, 0.1), requires, qMin, complexity);
    }

    static final CellDemand CELL = cell(0.5, Complexity.MEDIUM, Requirements.NONE);

    private static List<ModelProfile> randomRegistry(Random random, int size) {
        List<ModelProfile> models = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            models.add(new ModelProfile("m" + i, "p" + random.nextInt(3), random.nextDouble(), random.nextDouble(),
                    random.nextDouble(), 100 + random.nextInt(2000), 20 + random.nextInt(200),
                    random.nextInt(4) == 0 ? 0 : random.nextDouble() * 15, random.nextDouble() * 75,
                    random.nextInt(3) == 0 ? random.nextDouble() * 3 : 0, random.nextBoolean() ? FULL : LOOSE, false));
        }
        return models;
    }

    @RepeatedTest(50)
    void noFrontierModelIsDominatedAndEveryPrunedOneIs() {
        Random random = new Random(System.nanoTime());
        List<Candidate> feasible = randomRegistry(random, 2 + random.nextInt(25)).stream()
                .map(m -> Candidate.of(CELL, m)).toList();

        List<Candidate> frontier = Router.frontier(feasible);

        assertThat(frontier).isNotEmpty();
        for (Candidate member : frontier) {
            assertThat(feasible).noneMatch(other -> other.dominates(member));
        }
        for (Candidate pruned : feasible) {
            if (!frontier.contains(pruned)) {
                assertThat(frontier).anyMatch(member -> member.dominates(pruned));
            }
        }
    }

    @RepeatedTest(50)
    void normalizedCostAndLatencyStayInTheUnitIntervalAndKeepTheirOrder() {
        Random random = new Random(System.nanoTime());
        List<Candidate> normalized = Router.normalize(randomRegistry(random, 1 + random.nextInt(25)).stream()
                .map(m -> Candidate.of(CELL, m)).toList());

        for (Candidate a : normalized) {
            assertThat(a.costHat()).isBetween(0.0, 1.0);
            assertThat(a.latencyHat()).isBetween(0.0, 1.0);
            for (Candidate b : normalized) {
                if (a.cost() < b.cost()) {
                    assertThat(a.costHat()).isLessThanOrEqualTo(b.costHat());
                }
            }
        }
    }

    @Test
    void oneCandidateOrEqualValuesNormalizeToZeroWithoutDividingByZero() {
        Candidate only = Candidate.of(CELL, model("a", "x", 0.9, 300, 80, 3, 15, 0, FULL));
        assertThat(Router.normalize(List.of(only)).getFirst().costHat()).isZero();
        assertThat(Router.normalize(List.of(only, only))).allSatisfy(c -> assertThat(c.latencyHat()).isZero());
        Candidate free = Candidate.of(CELL, model("local", "ollama", 0.7, 200, 40, 0, 0, 0, FULL));
        assertThat(Router.normalize(List.of(only, free))).allSatisfy(c -> assertThat(c.costHat()).isBetween(0.0, 1.0));
    }

    @RepeatedTest(30)
    void everyProfilePicksAFeasibleFrontierModelAtOrAboveTheFloor() {
        Random random = new Random(System.nanoTime());
        List<ModelProfile> registry = randomRegistry(random, 3 + random.nextInt(20));
        for (RoutingProfile profile : RoutingProfile.values()) {
            Router.Route route = Router.route(CELL, profile, registry);
            route.primary().ifPresent(primary -> {
                assertThat(primary.quality()).isGreaterThanOrEqualTo(CELL.qMin());
                assertThat(route.frontier()).contains(primary);
                assertThat(route.fallbacks()).hasSizeLessThanOrEqualTo(2).doesNotContain(primary);
            });
        }
    }

    @Test
    void ecoTakesTheCheapModelThatClearsTheFloorAndPenalizesHiddenReasoning() {
        ModelProfile frontierModel = model("big", "anthropic", 0.92, 600, 60, 4, 20, 0, FULL);
        ModelProfile cheap = model("small", "anthropic", 0.70, 300, 120, 0.1, 0.5, 0, FULL);
        ModelProfile thinker = model("thinker", "other", 0.72, 300, 120, 0.1, 0.5, 2.5, FULL);

        Router.Route eco = Router.route(CELL, RoutingProfile.ECO, List.of(frontierModel, cheap, thinker));

        assertThat(eco.primary().orElseThrow().model().id()).isEqualTo("small");
    }

    @Test
    void qualityBreaksATieCloserThanOnePointFiveHundredthsByCost() {
        ModelProfile dear = model("dear", "a", 0.90, 300, 80, 5, 25, 0, FULL);
        ModelProfile cheaper = model("cheaper", "b", 0.89, 300, 80, 2, 10, 0, FULL);
        ModelProfile clearlyBetter = model("best", "c", 0.95, 300, 80, 9, 45, 0, FULL);

        assertThat(Router.route(CELL, RoutingProfile.QUALITY, List.of(dear, cheaper)).primary().orElseThrow()
                .model().id()).isEqualTo("cheaper");
        assertThat(Router.route(CELL, RoutingProfile.QUALITY, List.of(dear, cheaper, clearlyBetter)).primary()
                .orElseThrow().model().id()).isEqualTo("best");
    }

    @Test
    void speedTakesTheFastestModelWithStrictJsonAndIgnoresCost() {
        ModelProfile fastLoose = model("fast-loose", "a", 0.8, 100, 300, 1, 5, 0, LOOSE);
        ModelProfile fastDear = model("fast-dear", "b", 0.8, 150, 250, 10, 60, 0, FULL);
        ModelProfile slowCheap = model("slow-cheap", "c", 0.8, 800, 40, 0.1, 0.5, 0, FULL);

        Router.Route speed = Router.route(CELL, RoutingProfile.SPEED, List.of(fastLoose, fastDear, slowCheap));

        assertThat(speed.primary().orElseThrow().model().id()).isEqualTo("fast-dear");
        assertThat(speed.fallbacks()).extracting(c -> c.model().id()).doesNotContain("fast-loose");
    }

    @Test
    void aCellNoModelCanServeIsBlockedNeverServedBelowItsFloor() {
        CellDemand strict = cell(0.95, Complexity.HIGH, new Requirements(true, true, 64_000, false));
        ModelProfile weak = model("weak", "a", 0.6, 300, 80, 1, 5, 0, FULL);
        ModelProfile shortContext = model("short", "b", 0.99, 300, 80, 1, 5, 0,
                new ModelProfile.Capabilities(true, true, 32_000, false));

        Router.Route route = Router.route(strict, RoutingProfile.QUALITY, List.of(weak, shortContext));

        assertThat(route.blocked()).isTrue();
        assertThat(route.blockedBecause()).contains("0.95");
    }

    @Test
    void fallbacksComeFromAnotherProviderFirst() {
        ModelProfile a1 = model("a1", "anthropic", 0.90, 300, 80, 3, 15, 0, FULL);
        ModelProfile a2 = model("a2", "anthropic", 0.89, 300, 80, 3, 15, 0, FULL);
        ModelProfile b1 = model("b1", "openai", 0.80, 300, 80, 3, 15, 0, FULL);

        Router.Route route = Router.route(CELL, RoutingProfile.QUALITY, List.of(a1, a2, b1));

        assertThat(route.primary().orElseThrow().model().id()).isEqualTo("a1");
        assertThat(route.fallbacks()).extracting(c -> c.model().id()).containsExactly("b1", "a2");
    }

    @Test
    void standardShiftsTowardQualityAsComplexityGrowsAndTowardLatencyWhenAPersonWaits() {
        double[] low = RoutingProfile.standardWeights(cell(0.5, Complexity.LOW, Requirements.NONE));
        double[] high = RoutingProfile.standardWeights(cell(0.5, Complexity.HIGH, Requirements.NONE));
        CellDemand waiting = new CellDemand("tech-lead::*", 10_000, 1_000, Latency.INTERACTIVE,
                new Weights(0.2, 0.3, 0.5), Requirements.NONE, 0.5, Complexity.MEDIUM);
        double[] interactive = RoutingProfile.standardWeights(waiting);
        double[] medium = RoutingProfile.standardWeights(cell(0.5, Complexity.MEDIUM, Requirements.NONE));

        assertThat(high[0]).isGreaterThan(low[0]);
        assertThat(interactive[2]).isGreaterThan(medium[2]);
        assertThat(low[0] + low[1] + low[2]).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-9));
    }

    @Test
    void effectiveCostAndLatencyFollowTheSpecFormulas() {
        ModelProfile m = model("m", "a", 0.8, 400, 50, 3, 15, 1.0, FULL);
        // C = (40,000 * 3 + 4,000 * 2 * 15) / 1e6 = 0.24; L = 400 + 1000 * 4,000 * 2 / 50 = 160,400 ms
        assertThat(CELL.cost(m)).isCloseTo(0.24, org.assertj.core.data.Offset.offset(1e-12));
        assertThat(CELL.latency(m)).isCloseTo(160_400, org.assertj.core.data.Offset.offset(1e-6));
    }
}
