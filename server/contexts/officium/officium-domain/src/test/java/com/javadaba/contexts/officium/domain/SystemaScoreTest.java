package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.SystemaScore.Modifier;
import com.javadaba.contexts.officium.domain.SystemaScore.SubMetric;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemaScoreTest {

    private static final List<Modifier> NONE = List.of();

    @Test
    void weightsAverageTheMeasuredSubMetrics() {
        // 0.7*100 + 0.3*50 = 85
        assertEquals(OptionalInt.of(85), SystemaScore.compute("tests",
                List.of(new SubMetric("pass-rate", 100.0), new SubMetric("suites-green", 50.0)), NONE));
    }

    @Test
    void anUnmeasuredSubMetricSharesItsWeightOutAmongTheRest() {
        assertEquals(OptionalInt.of(60), SystemaScore.compute("tests",
                List.of(new SubMetric("pass-rate", 60.0), new SubMetric("suites-green", null)), NONE));
    }

    @Test
    void nothingMeasuredIsNoScoreNeverZero() {
        assertTrue(SystemaScore.compute("tests",
                List.of(new SubMetric("pass-rate", null)), NONE).isEmpty());
        assertTrue(SystemaScore.compute("tests", List.of(), NONE).isEmpty());
    }

    @Test
    void theScoreIsClampedAtBothEnds() {
        List<SubMetric> perfect = List.of(new SubMetric("pass-rate", 100.0));
        List<SubMetric> zero = List.of(new SubMetric("pass-rate", 0.0));
        assertEquals(OptionalInt.of(100),
                SystemaScore.compute("tests", perfect, List.of(new Modifier("bonus", 20, 1))));
        assertEquals(OptionalInt.of(1), SystemaScore.compute("tests", zero, NONE));
    }

    @Test
    void roundsHalfUpAndAppliesFlatThenMultipliers() {
        // 70.5 rounds to 71
        assertEquals(OptionalInt.of(71), SystemaScore.compute("tests",
                List.of(new SubMetric("pass-rate", 70.5)), NONE));
        // (80 + 10) * 0.5 = 45
        assertEquals(OptionalInt.of(45), SystemaScore.compute("tests", List.of(new SubMetric("pass-rate", 80.0)),
                List.of(new Modifier("flat", 10, 1), new Modifier("half", 0, 0.5))));
    }

    @Test
    void coverageIsAKnownDomainThatToleratesAHalfPointDrop() {
        assertEquals("4", SystemaScore.FORMULA_VERSION);
        assertEquals(0.5, SystemaScore.tolerance("coverage"));
        assertEquals(0, SystemaScore.tolerance("tests"));
        // 0.5*80 + 0.5*60 = 70
        assertEquals(OptionalInt.of(70), SystemaScore.compute("coverage",
                List.of(new SubMetric("line", 80.0), new SubMetric("branch", 60.0)), NONE));
    }

    @Test
    void unknownDomainsAndSubMetricsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> SystemaScore.compute("vibes", List.of(), NONE));
        assertThrows(IllegalArgumentException.class, () -> SystemaScore.compute("tests",
                List.of(new SubMetric("total", 99.0)), NONE));
        assertThrows(IllegalArgumentException.class, () -> SystemaScore.compute("tests",
                List.of(new SubMetric("pass-rate", 101.0)), NONE));
    }

    @Test
    void architectureSharesAnUnmeasuredModularityOutAmongTheMeasured() {
        // 0.3*80 + 0.25*60 + 0.25*40 + 0.2*100 = 69
        assertEquals(OptionalInt.of(69), SystemaScore.compute("architecture", List.of(
                new SubMetric("pattern-layer", 80.0), new SubMetric("modularity", 60.0),
                new SubMetric("complexity", 40.0), new SubMetric("code-health", 100.0)), NONE));
        // (0.3*80 + 0.25*40 + 0.2*100) / 0.75 = 72
        assertEquals(OptionalInt.of(72), SystemaScore.compute("architecture", List.of(
                new SubMetric("pattern-layer", 80.0), new SubMetric("modularity", null),
                new SubMetric("complexity", 40.0), new SubMetric("code-health", 100.0)), NONE));
    }

    @Test
    void aJudgedSubMetricHasItsOwnToleranceAndTheDomainTheWeightedOne() {
        assertEquals(10, SystemaScore.tolerance("architecture", "modularity"));
        assertEquals(0, SystemaScore.tolerance("architecture", "complexity"));
        assertEquals(3, SystemaScore.tolerance("architecture"));
    }

    @Test
    void theRegistrySetsTheModifierPointsAndTheClientSendsOnlyACount() {
        List<Modifier> resolved = SystemaScore.resolve("architecture",
                List.of(new Modifier("package-cycle", 2, 1), new Modifier("archunit-green", 1, 1)));
        assertEquals(-20, resolved.get(0).flat());
        assertEquals(5, resolved.get(1).flat());
        // 70 - 20 + 5 = 55
        assertEquals(OptionalInt.of(55), SystemaScore.compute("architecture",
                List.of(new SubMetric("complexity", 70.0)), resolved));
    }

    @Test
    void anUnknownModifierIsRefusedAndOtherDomainsPassThrough() {
        assertThrows(IllegalArgumentException.class, () -> SystemaScore.resolve("architecture",
                List.of(new Modifier("free-points", 50, 1))));
        List<Modifier> raw = List.of(new Modifier("bonus", 20, 1));
        assertEquals(raw, SystemaScore.resolve("tests", raw));
    }
}
