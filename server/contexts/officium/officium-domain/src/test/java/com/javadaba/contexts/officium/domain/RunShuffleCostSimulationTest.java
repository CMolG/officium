package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.TreeMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * card://JAVA-2316: what Eco costs when refine is shuffled. Measured basis: a refine session is .80 on Opus at
 * high effort (169 sessions, 42) against about .65 on Sonnet (/bin/bash.033 a turn). Effort is not priced here: the
 * model alone moves the cost, so the expected figure is a floor on the effort effect.
 */
class RunShuffleCostSimulationTest {

    private static final int CARDS = 10_000;
    private static final double OPUS_SESSION = 3.80;
    private static final double SONNET_SESSION = 1.65;
    private static final RoleMatrix ECO = WorkProfiles.builtin(WorkProfiles.ECO).orElseThrow().matrix();

    @Test
    void ecoRefineSplitsEvenlyOverTheEightCellsAndCostsAboutAQuarterLess() {
        RunShuffle shuffle = RunShuffle.over(ECO, Set.of(Phase.ACTION, Phase.DEPLOY, Phase.REFINE));
        RunConfig configured = ECO.runConfig(Category.FEATURE, null, Status.REFINE).orElseThrow();
        Map<String, Integer> cells = new TreeMap<>();
        Map<String, Integer> models = new TreeMap<>();
        IntStream.range(0, CARDS).forEach(i -> {
            RunConfig run = shuffle.apply(UUID.randomUUID(), Category.FEATURE, null, Status.REFINE, configured);
            cells.merge(run.model() + "/" + run.effort(), 1, Integer::sum);
            models.merge(run.model(), 1, Integer::sum);
        });

        double opus = models.get("claude-opus-5-5") / (double) CARDS;
        double expected = opus * OPUS_SESSION + (1 - opus) * SONNET_SESSION;
        System.out.printf("refine draws over %d cards (eco, shuffle on refine)%n", CARDS);
        cells.forEach((cell, n) -> System.out.printf("  %-28s %5.1f%%%n", cell, 100.0 * n / CARDS));
        System.out.printf("opus share %.1f%%, expected $%.2f per refine against $%.2f configured (%.0f%%)%n",
                100 * opus, expected, OPUS_SESSION, 100 * (expected - OPUS_SESSION) / OPUS_SESSION);

        assertThat(cells).hasSize(8);
        assertThat(opus).isBetween(0.48, 0.52);
        cells.values().forEach(n -> assertThat(n / (double) CARDS).isBetween(0.11, 0.14));
        assertThat(expected).isBetween(2.6, 2.85);
    }
}
