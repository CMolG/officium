package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.SystemaGate.ModuleCoverage;
import com.javadaba.contexts.officium.domain.SystemaGate.Report;
import com.javadaba.contexts.officium.domain.SystemaGate.Thresholds;
import com.javadaba.contexts.officium.domain.SystemaGate.Verdict;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SystemaGateTest {

    private static Report report(double line, Set<String> ratchet, int red) {
        return new Report(Map.of("m", new ModuleCoverage(line, 50.0, 80.0, 80.0, 0)), ratchet, red, Set.of(), Set.of(),
                RAN);
    }

    private static final Set<String> RAN = Set.of("duplication", "complexity-ts", "complexity-java");

    private static Report unmutated(double line) {
        return new Report(Map.of("m", new ModuleCoverage(line, 50.0)), Set.of(), 0, Set.of(), Set.of(), RAN);
    }

    private static Verdict verdict(Report base, Report sweep, Set<String> changed) {
        return SystemaGate.evaluate(base, sweep, changed, Thresholds.DEFAULTS).verdict();
    }

    private static Report combined(double line, Double combined) {
        return new Report(Map.of("m", new ModuleCoverage(line, 50.0).withCombined(combined)), Set.of(), 0, Set.of(),
                Set.of(), RAN);
    }

    @Test
    void aCombinedDropFailsEvenWhenTheUnitFigureHolds() {
        var result = SystemaGate.evaluate(combined(80, 90.0), combined(80, 85.0), Set.of("m"), Thresholds.DEFAULTS);
        assertThat(result.conditions()).anyMatch(c -> c.name().equals("coverage-drop") && !c.passed()
                && c.detail().contains("combined line"));
    }

    @Test
    void aUnitDropIsIgnoredWhileCombinedHoldsAndNeverMixesTheTwo() {
        assertThat(SystemaGate.evaluate(combined(80, 90.0), combined(70, 90.0), Set.of("m"), Thresholds.DEFAULTS)
                .conditions()).anyMatch(c -> c.name().equals("coverage-drop") && c.passed());
        // The baseline has no combined: unit is compared with unit, so 90 (combined) is never read against 70 (unit).
        assertThat(SystemaGate.evaluate(combined(80, null), combined(79.9, 99.0), Set.of("m"), Thresholds.DEFAULTS)
                .conditions()).anyMatch(c -> c.name().equals("coverage-drop") && c.passed());
    }

    @Test
    void aOneSidedSweepAgainstAUnionBaselineComparesUnitWithUnit() {
        // The baseline is a union (93, unit 80); the sweep is unit only (its combined is not a union, so none reaches the gate).
        var result = SystemaGate.evaluate(combined(80, 93.0), combined(80, null), Set.of("m"), Thresholds.DEFAULTS);
        assertThat(result.conditions()).anyMatch(c -> c.name().equals("coverage-drop") && c.passed()
                && !c.detail().contains("combined line"));
    }

    @Test
    void aUnionSweepAgainstAOneSidedBaselineComparesUnitWithUnit() {
        // The baseline is unit only (90); the sweep is a union (92) whose unit fell to 85: 90 is never read against 92.
        var result = SystemaGate.evaluate(combined(90, null), combined(85, 92.0), Set.of("m"), Thresholds.DEFAULTS);
        assertThat(result.conditions()).anyMatch(c -> c.name().equals("coverage-drop") && !c.passed()
                && !c.detail().contains("combined line"));
    }

    @Test
    void anUnchangedHealthyModulePasses() {
        assertThat(verdict(report(80, Set.of(), 0), report(80, Set.of(), 0), Set.of("m"))).isEqualTo(Verdict.PASSED);
    }

    @Test
    void aDropOfExactlyTheToleranceStillPassesAndAbovePassesNot() {
        assertThat(verdict(report(80, Set.of(), 0), report(79.5, Set.of(), 0), Set.of("m"))).isEqualTo(Verdict.PASSED);
        assertThat(verdict(report(80, Set.of(), 0), report(79.49, Set.of(), 0), Set.of("m"))).isEqualTo(Verdict.FAILED);
    }

    @Test
    void aDropOnAnUnchangedModuleIsIgnoredAndNothingMeasuredNeverPasses() {
        assertThat(verdict(report(80, Set.of(), 0), report(10, Set.of(), 0), Set.of("other")))
                .isEqualTo(Verdict.NOT_MEASURED);
    }

    @Test
    void aNewRatchetFindingFailsAndAnOldOneDoesNot() {
        assertThat(verdict(report(80, Set.of("ratchet:a"), 0), report(80, Set.of("ratchet:a"), 0), Set.of("m")))
                .isEqualTo(Verdict.PASSED);
        var result = SystemaGate.evaluate(report(80, Set.of("ratchet:a"), 0),
                report(80, Set.of("ratchet:a", "ratchet:b"), 0),
                Set.of("m"), Thresholds.DEFAULTS);
        assertThat(result.verdict()).isEqualTo(Verdict.FAILED);
        assertThat(result.conditions()).anyMatch(c -> c.detail().contains("ratchet:b") && !c.passed());
    }

    @Test
    void aRedSuiteFailsEvenWhenNothingElseWasMeasured() {
        assertThat(verdict(null, report(80, Set.of(), 1), Set.of("m"))).isEqualTo(Verdict.FAILED);
    }

    private static Report mutated(Double score, int newSurvivors) {
        return new Report(Map.of("m", new ModuleCoverage(80.0, 50.0, score, 90.0, newSurvivors)), Set.of(), 0, Set.of(),
                Set.of(), RAN);
    }

    @Test
    void aMutationScoreUnderTheFloorFailsAndNamesTheNewSurvivors() {
        var result = SystemaGate.evaluate(mutated(90.0, 0), mutated(60.0, 4), Set.of("m"), Thresholds.DEFAULTS);
        assertThat(result.verdict()).isEqualTo(Verdict.FAILED);
        assertThat(result.conditions()).anyMatch(
                c -> c.name().equals("mutation-score") && !c.passed() && c.detail().contains("4 new survivors"));
    }

    @Test
    void aMutationScoreAtTheFloorPassesAndAnOverriddenFloorIsHonored() {
        assertThat(verdict(mutated(90.0, 0), mutated(70.0, 1), Set.of("m"))).isEqualTo(Verdict.PASSED);
        assertThat(SystemaGate.evaluate(mutated(90.0, 0), mutated(70.0, 1), Set.of("m"),
                Thresholds.of(null, 80.0)).verdict()).isEqualTo(Verdict.FAILED);
    }

    @Test
    void aSweepWithoutAMutationScoreNeverPassesButOtherFailuresStillShow() {
        assertThat(verdict(unmutated(80), unmutated(80), Set.of("m"))).isEqualTo(Verdict.NOT_MEASURED);
        assertThat(verdict(null, report(80, Set.of(), 1), Set.of("m"))).isEqualTo(Verdict.FAILED);
    }

    @Test
    void noSweepReportIsNotMeasured() {
        assertThat(verdict(report(80, Set.of(), 0), null, Set.of("m"))).isEqualTo(Verdict.NOT_MEASURED);
    }

    private static Report quality(Set<String> blocks, Set<String> functions, Set<String> ran) {
        return new Report(Map.of("m", new ModuleCoverage(80.0, 50.0, 80.0, 80.0, 0)), Set.of(), 0, blocks, functions,
                ran);
    }

    @Test
    void aNewDuplicatedBlockOrComplexFunctionFailsAndAnOldOneDoesNot() {
        var base = quality(Set.of("dup:old"), Set.of("complexity:a#f"), RAN);
        assertThat(verdict(base, quality(Set.of("dup:old"), Set.of("complexity:a#f"), RAN), Set.of("m")))
                .isEqualTo(Verdict.PASSED);
        var result = SystemaGate.evaluate(base, quality(Set.of("dup:old", "dup:new"),
                Set.of("complexity:a#f", "complexity:b#g"), RAN), Set.of("m"), Thresholds.DEFAULTS);
        assertThat(result.verdict()).isEqualTo(Verdict.FAILED);
        assertThat(result.conditions()).anyMatch(c -> c.name().equals("no-new-duplicated-block") && !c.passed()
                && c.detail().contains("dup:new"));
        assertThat(result.conditions()).anyMatch(c -> c.name().equals("no-new-complex-function") && !c.passed()
                && c.detail().contains("complexity:b#g"));
    }

    @Test
    void anInstrumentThatDidNotRunIsNotMeasuredNeverPassed() {
        var base = quality(Set.of(), Set.of(), RAN);
        var sweep = quality(Set.of(), Set.of(), Set.of("duplication", "complexity-ts"));
        var result = SystemaGate.evaluate(base, sweep, Set.of("m"), Thresholds.DEFAULTS);
        assertThat(result.verdict()).isEqualTo(Verdict.NOT_MEASURED);
        assertThat(result.conditions()).anyMatch(c -> c.name().equals("no-new-complex-function") && !c.measured());
        assertThat(result.conditions()).anyMatch(c -> c.name().equals("no-new-duplicated-block") && c.passed());
    }

    @Test
    void aConditionCanBeSwitchedOff() {
        var off = Thresholds.of(null, null, false, false);
        var base = quality(Set.of(), Set.of(), Set.of());
        var result = SystemaGate.evaluate(base, quality(Set.of("dup:new"), Set.of(), Set.of()), Set.of("m"), off);
        assertThat(result.conditions()).noneMatch(c -> c.name().equals("no-new-duplicated-block")
                || c.name().equals("no-new-complex-function"));
    }
}
