package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JAVA-2351: a suite judged by its budget, a tier, and carried proofs (contract §8.12). */
class SuiteBudgetTest {

    private static final Instant T0 = Instant.parse("2026-11-01T00:00:00Z");
    private static final Actor RUNNER = Actor.agent(UUID.randomUUID(), "Test runner");
    private static final Pattern ROW = Pattern.compile("\\[([0-9.]+), ([01]), \"([^\"]*)\", (\\d+), (\\d+), (\\d+)]");

    private static SuiteTrend.Point point(int index, double seconds, boolean ok, Double budget, String measure,
            Double cpu, boolean carried) {
        return new SuiteTrend.Point("ref" + index, T0.plusSeconds(index), ok, seconds, "m", 1, 4, 4, "integration",
                budget, measure, cpu, carried);
    }

    private static SuiteTrend.Point ran(int index, double seconds, Double budget) {
        return point(index, seconds, true, budget, null, null, false);
    }

    private static List<SuiteTrend.Point> newestFirst(List<SuiteTrend.Point> oldestFirst) {
        List<SuiteTrend.Point> copy = new ArrayList<>(oldestFirst);
        Collections.reverse(copy);
        return copy;
    }

    @Test
    void albumE2eReplayedWithAThirtySecondBudgetIsFlaggedAtTheFirstRunOverIt() throws IOException {
        List<SuiteTrend.Point> series = albumSeries(30.0);
        int firstFlagged = -1;
        int flaggedByBudget = 0;
        for (int step = 0; step < series.size(); step++) {
            List<SuiteTrend.Point> seen = series.subList(0, step + 1);
            SuiteTrend trend = SuiteTrend.of("album-e2e", newestFirst(seen));
            SuiteTrend.Point measured = newestFirst(seen).stream().filter(SuiteTrend.Point::ok).findFirst()
                    .orElse(null);
            boolean expected = measured != null && measured.seconds() > 30;
            assertThat(trend.growing()).as("step %d", step).isEqualTo(expected);
            if (expected) {
                flaggedByBudget++;
                firstFlagged = firstFlagged < 0 ? step : firstFlagged;
            }
        }
        int firstPassingOver = 0;
        while (!(series.get(firstPassingOver).ok() && series.get(firstPassingOver).seconds() > 30)) {
            firstPassingOver++;
        }
        assertThat(firstFlagged).isEqualTo(firstPassingOver);

        List<SuiteTrend.Point> noBudget = albumSeries(null);
        int flaggedByMedian = 0;
        for (int step = 0; step < noBudget.size(); step++) {
            if (SuiteTrend.of("album-e2e", newestFirst(noBudget.subList(0, step + 1))).growing()) {
                flaggedByMedian++;
            }
        }
        // The reason for the card: the median followed the rise, so it flagged fewer steps.
        assertThat(flaggedByMedian).isLessThan(flaggedByBudget);
    }

    @Test
    void theBudgetRuleIsNamedAndTheMedianRuleStaysWithoutOne() {
        SuiteTrend withBudget = SuiteTrend.of("s", List.of(ran(2, 40, 30.0), ran(1, 20, null)));
        SuiteTrend without = SuiteTrend.of("s", List.of(ran(2, 40, null), ran(1, 20, null)));

        assertThat(withBudget.rule()).isEqualTo("budget");
        assertThat(withBudget.budgetSeconds()).isEqualTo(30.0);
        assertThat(withBudget.growing()).isTrue();
        assertThat(without.rule()).isEqualTo("median");
        assertThat(without.growing()).isFalse();
    }

    @Test
    void exactlyAtTheBudgetIsNotGrowing() {
        assertThat(SuiteTrend.of("s", List.of(ran(1, 30, 30.0))).growing()).isFalse();
        assertThat(SuiteTrend.of("s", List.of(ran(1, 30.1, 30.0))).growing()).isTrue();
    }

    @Test
    void theMeasuredRunsBudgetWinsOverAnEarlierOne() {
        assertThat(SuiteTrend.of("s", List.of(ran(2, 45, 60.0), ran(1, 45, 30.0))).growing()).isFalse();
        SuiteTrend dropped = SuiteTrend.of("s", List.of(ran(2, 45, null), ran(1, 45, 30.0)));
        assertThat(dropped.rule()).isEqualTo("median");
        assertThat(dropped.growing()).isFalse();
    }

    @Test
    void aCarriedRunIsNeverMeasuredAndNeverAGap() {
        SuiteTrend.Point carried = point(3, 0, true, 30.0, null, null, true);
        SuiteTrend trend = SuiteTrend.of("s", List.of(carried, ran(2, 40, 30.0), ran(1, 20, 30.0)));

        assertThat(trend.latest()).isSameAs(carried);
        assertThat(trend.growing()).isTrue();
        assertThat(trend.compared()).isEqualTo(1);
    }

    @Test
    void aWindowOfOnlyCarriedRunsHasNoVerdict() {
        SuiteTrend trend = SuiteTrend.of("s",
                List.of(point(2, 0, true, 30.0, null, null, true), point(1, 0, true, 30.0, null, null, true)));

        assertThat(trend.growing()).isFalse();
        assertThat(trend.median()).isNull();
        assertThat(trend.basis()).isNull();
    }

    @Test
    void aFailedRunOverTheBudgetIsNotMeasured() {
        SuiteTrend trend = SuiteTrend.of("s",
                List.of(point(2, 90, false, 30.0, null, null, false), ran(1, 20, 30.0)));

        assertThat(trend.growing()).isFalse();
    }

    @Test
    void aCpuBudgetIsJudgedByCpuTimeNotWallTime() {
        assertThat(SuiteTrend.of("s", List.of(point(1, 50, true, 30.0, "cpu", 20.0, false))).growing()).isFalse();
        assertThat(SuiteTrend.of("s", List.of(point(1, 10, true, 30.0, "cpu", 31.0, false))).growing()).isTrue();
    }

    @Test
    void aCpuBudgetWithoutACpuFigureFallsBackToTheMedian() {
        SuiteTrend trend = SuiteTrend.of("s", List.of(point(1, 50, true, 30.0, "cpu", null, false)));

        assertThat(trend.rule()).isEqualTo("median");
        assertThat(trend.growing()).isFalse();
        assertThat(trend.budgetSeconds()).isEqualTo(30.0);
    }

    @Test
    void theTierIsTheLatestNonNullOneAndTheFirstFigureIsPassedThrough() {
        SuiteTrend.Point first = ran(0, 24, null);
        SuiteTrend.Point untiered = new SuiteTrend.Point("r", T0.plusSeconds(5), true, 9, "m", 1, 4, 4);
        SuiteTrend trend = SuiteTrend.of("s", List.of(untiered, ran(2, 10, null)), first);

        assertThat(trend.tier()).isEqualTo("integration");
        assertThat(trend.first()).isSameAs(first);
    }

    @Test
    void invalidOptionalFieldsAreRefusedWithTheirOwnCode() {
        assertCode(new TestRun.SuiteResult("s", true, 1, "bad tier!", null, null, null, false), "invalid_tier");
        assertCode(new TestRun.SuiteResult("s", true, 1, "x".repeat(41), null, null, null, false), "invalid_tier");
        assertCode(new TestRun.SuiteResult("s", true, 1, null, 0.0, null, null, false), "invalid_budget_seconds");
        assertCode(new TestRun.SuiteResult("s", true, 1, null, 86_401.0, null, null, false),
                "invalid_budget_seconds");
        assertCode(new TestRun.SuiteResult("s", true, 1, null, 30.0, "gpu", null, false), "invalid_budget_measure");
        assertCode(new TestRun.SuiteResult("s", true, 1, null, null, "cpu", null, false), "invalid_budget_measure");
        assertCode(new TestRun.SuiteResult("s", true, 1, null, null, null, -1.0, false), "invalid_cpu_seconds");
        assertCode(new TestRun.SuiteResult("s", false, 1, null, null, null, null, true), "invalid_carried");
        assertCode(new TestRun.SuiteResult("s", true, 1, null, null, null, null, true, true), "invalid_audited");
    }

    @Test
    void anAuditedSuiteKeepsItsSecondsAndTheTrendCountsAuditsAndMisses() {
        TestRun run = TestRun.recorded(UUID.randomUUID(), "abc", "main", "m", T0, null, null,
                List.of(new TestRun.SuiteResult("a", false, 12, null, null, null, null, false, true)), RUNNER, T0);
        assertThat(run.suites().get(0).audited()).isTrue();
        assertThat(run.suites().get(0).seconds()).isEqualTo(12);

        SuiteTrend.Point pass = new SuiteTrend.Point("r1", T0, true, 5, "m", 1, 4, 4, null, null, null, null, false,
                true);
        SuiteTrend.Point miss = new SuiteTrend.Point("r2", T0.plusSeconds(1), false, 5, "m", 1, 4, 4, null, null,
                null, null, false, true);
        SuiteTrend trend = SuiteTrend.of("a", List.of(miss, pass));
        assertThat(trend.audits()).isEqualTo(2);
        assertThat(trend.misses()).isEqualTo(1);
    }

    @Test
    void aCarriedSuiteIsStoredWithZeroSecondsAndAValidSuiteKeepsItsFields() {
        TestRun run = TestRun.recorded(UUID.randomUUID(), "abc", "main", "m", T0, null, null,
                List.of(new TestRun.SuiteResult("a", true, 12, " fast ", 30.0, "cpu", 9.0, true)), RUNNER, T0);

        TestRun.SuiteResult suite = run.suites().get(0);
        assertThat(suite.seconds()).isZero();
        assertThat(suite.tier()).isEqualTo("fast");
        assertThat(suite.budgetSeconds()).isEqualTo(30.0);
        assertThat(suite.budgetMeasure()).isEqualTo("cpu");
        assertThat(suite.carried()).isTrue();
        assertThat(run.totalSeconds()).isZero();
        assertThat(run.failed()).isZero();
    }

    private static void assertCode(TestRun.SuiteResult suite, String code) {
        assertThatThrownBy(() -> TestRun.recorded(UUID.randomUUID(), "abc", "main", "m", T0, null, null,
                List.of(suite), RUNNER, T0)).isInstanceOf(OfficiumException.class).extracting("code").isEqualTo(code);
    }

    private static List<SuiteTrend.Point> albumSeries(Double budget) throws IOException {
        try (InputStream in = SuiteBudgetTest.class.getResourceAsStream("/album-e2e-series.json")) {
            Matcher rows = ROW.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            List<SuiteTrend.Point> series = new ArrayList<>();
            while (rows.find()) {
                series.add(new SuiteTrend.Point("r" + series.size(), T0.plusSeconds(series.size()),
                        rows.group(2).equals("1"), Double.parseDouble(rows.group(1)), rows.group(3),
                        Integer.parseInt(rows.group(4)), Integer.parseInt(rows.group(5)),
                        Integer.parseInt(rows.group(6)), "integration", budget, null, null, false));
            }
            assertThat(series).hasSize(122);
            return series;
        }
    }
}
