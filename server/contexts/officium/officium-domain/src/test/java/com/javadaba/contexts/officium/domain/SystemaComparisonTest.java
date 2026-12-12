package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.SystemaComparison.DomainVerdict;
import com.javadaba.contexts.officium.domain.SystemaComparison.Finding;
import com.javadaba.contexts.officium.domain.SystemaComparison.Side;
import com.javadaba.contexts.officium.domain.SystemaComparison.Verdict;
import com.javadaba.contexts.officium.domain.SystemaScore.SubMetric;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemaComparisonTest {

    private static final Finding RED = new Finding("tests:red:api", "api suite is red", null,
            "commit abc, run 2026-11-21");

    private static Side tests(double passRate, double green, Finding... findings) {
        List<SubMetric> sub = List.of(new SubMetric("pass-rate", passRate), new SubMetric("suites-green", green));
        int score = SystemaScore.compute("tests", sub, List.of()).orElseThrow();
        return new Side("tests", score, sub, List.of(findings));
    }

    private static DomainVerdict only(List<Side> baseline, List<Side> sweep) {
        return SystemaComparison.compare(baseline, sweep).domains().getFirst();
    }

    @Test
    void anUnchangedPairHasNoRegression() {
        var result = SystemaComparison.compare(List.of(tests(100, 100)), List.of(tests(100, 100)));
        assertFalse(result.regressed());
        assertEquals(Verdict.UNCHANGED, result.domains().getFirst().verdict());
    }

    @Test
    void aRedSuiteRegressesTheDomainItsMetricsAndNamesTheFinding() {
        DomainVerdict v = only(List.of(tests(100, 100)), List.of(tests(90, 80, RED)));
        assertEquals(Verdict.REGRESSED, v.verdict());
        assertTrue(v.metrics().stream().allMatch(m -> m.verdict() == Verdict.REGRESSED));
        assertEquals(List.of(RED), v.newFindings());
        assertTrue(v.resolvedFindings().isEmpty());
    }

    @Test
    void theReverseImprovesAndResolvesTheFinding() {
        DomainVerdict v = only(List.of(tests(90, 80, RED)), List.of(tests(100, 100)));
        assertEquals(Verdict.IMPROVED, v.verdict());
        assertEquals(List.of(RED), v.resolvedFindings());
        assertTrue(v.newFindings().isEmpty());
    }

    @Test
    void notMeasuredOnOneSideIsNeverARegression() {
        Side unmeasured = new Side("tests", null, List.of(new SubMetric("pass-rate", null)), List.of());
        DomainVerdict v = only(List.of(tests(100, 100)), List.of(unmeasured));
        assertEquals(Verdict.NOT_MEASURED, v.verdict());
        assertEquals(Verdict.NOT_MEASURED, v.metrics().getFirst().verdict());
    }

    @Test
    void aDomainOnlyOneSideHasIsNotMeasured() {
        DomainVerdict v = only(List.of(), List.of(tests(100, 100)));
        assertEquals(Verdict.NOT_MEASURED, v.verdict());
    }

    @Test
    void anUnknownDomainIsRefused() {
        Side bogus = new Side("nope", 50, List.of(), List.of());
        assertThrows(IllegalArgumentException.class, () -> SystemaComparison.compare(List.of(bogus), List.of(bogus)));
    }
}
