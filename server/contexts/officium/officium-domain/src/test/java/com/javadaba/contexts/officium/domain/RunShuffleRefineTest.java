package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2316: shuffle mode draws the refine run when the profile names the phase, and only then. */
class RunShuffleRefineTest {

    private static final RoleMatrix ECO = WorkProfiles.builtin(WorkProfiles.ECO).orElseThrow().matrix();
    private static final RoleMatrix STANDARD = WorkProfiles.builtin(WorkProfiles.STANDARD).orElseThrow().matrix();
    private static final Set<Phase> WITH_REFINE = Set.of(Phase.ACTION, Phase.DEPLOY, Phase.REFINE);

    private static RunConfig drawn(RoleMatrix matrix, Set<Phase> phases, UUID card, Category category, Status status) {
        return RunShuffle.over(matrix, phases).apply(card, category, null, status,
                matrix.runConfig(category, null, status).orElseThrow());
    }

    private static Set<RunConfig> drawsOver(RoleMatrix matrix, Set<Phase> phases, Category category, Status status,
            int cards) {
        Set<RunConfig> seen = new HashSet<>();
        IntStream.range(0, cards).forEach(i -> seen.add(drawn(matrix, phases, UUID.randomUUID(), category, status)));
        return seen;
    }

    @Test
    void ecoRefineDrawsSonnetOrOpusAtLowToXhighBecauseItsConfiguredFamilyIsInItsPool() {
        Set<RunConfig> seen = drawsOver(ECO, WITH_REFINE, Category.FEATURE, Status.REFINE, 2_000);

        Set<RunConfig> pool = new HashSet<>();
        RunShuffle.EFFORTS.forEach(effort -> {
            pool.add(new RunConfig("claude-sonnet-5-5", effort));
            pool.add(new RunConfig("claude-opus-5-5", effort));
        });
        assertThat(seen).isEqualTo(pool);
    }

    @Test
    void theSameCardsRefineDrawIsTheSameOnEveryRead() {
        UUID card = UUID.randomUUID();
        RunConfig first = drawn(ECO, WITH_REFINE, card, Category.FEATURE, Status.REFINE);

        IntStream.range(0, 50).forEach(
                i -> assertThat(drawn(ECO, WITH_REFINE, card, Category.FEATURE, Status.REFINE)).isEqualTo(first));
    }

    @Test
    void withoutRefineInTheSetRefineKeepsTheConfiguredCell() {
        RunConfig configured = ECO.runConfig(Category.FEATURE, null, Status.REFINE).orElseThrow();

        assertThat(drawsOver(ECO, RunShuffle.DEFAULT_PHASES, Category.FEATURE, Status.REFINE, 200))
                .containsExactly(configured);
        assertThat(drawsOver(ECO, null, Category.FEATURE, Status.REFINE, 200)).containsExactly(configured);
    }

    @Test
    void ecoBuildsStayOnSonnetEvenWhenRefineIsDrawn() {
        Set<RunConfig> seen = drawsOver(ECO, WITH_REFINE, Category.FEATURE, Status.DOING, 2_000);

        assertThat(seen.stream().map(RunConfig::model).distinct()).containsExactly("claude-sonnet-5-5");
    }

    @Test
    void standardRefineStaysWithinTheFamiliesTheProfileUses() {
        Set<RunConfig> seen = drawsOver(STANDARD, WITH_REFINE, Category.FEATURE, Status.REFINE, 3_000);

        assertThat(seen.stream().map(RunConfig::model).distinct())
                .isSubsetOf("claude-haiku-5-5", "claude-sonnet-5-5", "claude-opus-5-5");
    }

    @Test
    void criticalRowsKeepTheirRefineCell() {
        for (Category category : Set.of(Category.SECURITY, Category.SPIKE)) {
            assertThat(drawsOver(ECO, WITH_REFINE, category, Status.REFINE, 200))
                    .containsExactly(ECO.runConfig(category, null, Status.REFINE).orElseThrow());
        }
    }

    @Test
    void reviewNotInTheSetKeepsItsCell() {
        assertThat(drawsOver(ECO, WITH_REFINE, Category.FEATURE, Status.REVIEW, 200))
                .containsExactly(ECO.runConfig(Category.FEATURE, null, Status.REVIEW).orElseThrow());
    }
}
