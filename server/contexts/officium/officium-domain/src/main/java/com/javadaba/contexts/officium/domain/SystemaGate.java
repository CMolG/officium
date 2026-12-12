package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The advisory quality gate of a sweep (card://JAVA-1604): coverage on changed modules not below the baseline by more
 * than a tolerance, a changed module's mutation score (JAVA-1611) not under a floor, no new ratchet debt, no new
 * duplicated block and no new complex function (JAVA-1612), no red suite. It is advisory: it gates nothing. A condition that could not be
 * measured never passes, and the gate is PASSED only when every condition is measured and passes.
 */
public final class SystemaGate {

    public enum Verdict {
        PASSED, FAILED, NOT_MEASURED
    }

    /**
     * One module's coverage percentages and mutation figures; {@code null} = not measured. The mutation score and its
     * baseline are percentages, and {@code newSurvivors} counts the surviving mutants the base side did not have.
     */
    public record ModuleCoverage(Double line, Double branch, Double mutation, Double mutationBaseline,
            int newSurvivors, Double lineCombined) {
        public ModuleCoverage(Double line, Double branch, Double mutation, Double mutationBaseline,
                int newSurvivors) {
            this(line, branch, mutation, mutationBaseline, newSurvivors, null);
        }

        public ModuleCoverage(Double line, Double branch) {
            this(line, branch, null, null, 0, null);
        }

        /** The same module with its combined (unit and e2e) line percentage; {@code null} = not measured (JAVA-2730). */
        public ModuleCoverage withCombined(Double combined) {
            return new ModuleCoverage(line, branch, mutation, mutationBaseline, newSurvivors, combined);
        }
    }

    /**
     * What the gate reads of one snapshot's coverage report: finding ids by kind, and the quality instruments that
     * actually ran ({@code duplication}, {@code complexity-ts}, {@code complexity-java}); a kind whose instruments
     * did not all run cannot be judged.
     */
    public record Report(Map<String, ModuleCoverage> modules, Set<String> ratchetFindings, int redSuites,
            Set<String> duplicatedBlocks, Set<String> complexFunctions, Set<String> instruments) {
    }

    public record Thresholds(double coverageDropPoints, boolean noNewRatchetDebt, boolean noRedSuite,
            double mutationScore, boolean noNewDuplicatedBlock, boolean noNewComplexFunction) {
        public static final Thresholds DEFAULTS = new Thresholds(0.5, true, true, 70.0, true, true);

        /** The thresholds a caller overrode, or {@code null} (the defaults) when it overrode none. */
        public static Thresholds of(Double coverageDropPoints, Double mutationScore) {
            return of(coverageDropPoints, mutationScore, null, null);
        }

        public static Thresholds of(Double coverageDropPoints, Double mutationScore, Boolean noNewDuplicatedBlock,
                Boolean noNewComplexFunction) {
            return coverageDropPoints == null && mutationScore == null && noNewDuplicatedBlock == null
                    && noNewComplexFunction == null
                            ? null
                            : new Thresholds(
                                    coverageDropPoints == null ? DEFAULTS.coverageDropPoints() : coverageDropPoints,
                                    true, true, mutationScore == null ? DEFAULTS.mutationScore() : mutationScore,
                                    noNewDuplicatedBlock == null || noNewDuplicatedBlock,
                                    noNewComplexFunction == null || noNewComplexFunction);
        }
    }

    public record Condition(String name, boolean measured, boolean passed, String detail) {
    }

    public record Result(Verdict verdict, List<Condition> conditions) {
    }

    private static final double EPSILON = 1e-9;

    private SystemaGate() {
    }

    public static Result evaluate(Report baseline, Report sweep, Set<String> changedModules, Thresholds t) {
        if (sweep == null) {
            return new Result(Verdict.NOT_MEASURED, List.of());
        }
        List<Condition> conditions = new ArrayList<>();
        conditions.add(coverage(baseline, sweep, changedModules, t.coverageDropPoints()));
        conditions.add(mutation(sweep, changedModules, t.mutationScore()));
        if (t.noNewRatchetDebt()) {
            conditions.add(ratchet(baseline, sweep));
        }
        if (t.noNewDuplicatedBlock()) {
            conditions.add(newFindings("no-new-duplicated-block", "duplicated block", baseline, sweep,
                    Set.of("duplication"), Report::duplicatedBlocks));
        }
        if (t.noNewComplexFunction()) {
            conditions.add(newFindings("no-new-complex-function", "complex function", baseline, sweep,
                    Set.of("complexity-ts", "complexity-java"), Report::complexFunctions));
        }
        if (t.noRedSuite()) {
            conditions.add(red(sweep));
        }
        boolean anyFailed = conditions.stream().anyMatch(c -> c.measured() && !c.passed());
        boolean allPassed = conditions.stream().allMatch(c -> c.measured() && c.passed());
        return new Result(anyFailed ? Verdict.FAILED : allPassed ? Verdict.PASSED : Verdict.NOT_MEASURED, conditions);
    }

    private static Condition coverage(Report base, Report sweep, Set<String> changed, double tolerance) {
        String name = "coverage-drop";
        if (base == null) {
            return new Condition(name, false, false, "The baseline has no coverage report");
        }
        List<String> drops = new ArrayList<>();
        int compared = 0;
        for (String module : changed) {
            ModuleCoverage before = base.modules().get(module);
            ModuleCoverage after = sweep.modules().get(module);
            if (before == null || after == null) {
                continue;
            }
            // Combined is compared with combined only when both sides carry it, else unit with unit (JAVA-2730).
            boolean combined = before.lineCombined() != null && after.lineCombined() != null;
            for (String metric : List.of("line", "branch")) {
                Double b = metric.equals("line") ? (combined ? before.lineCombined() : before.line()) : before.branch();
                Double a = metric.equals("line") ? (combined ? after.lineCombined() : after.line()) : after.branch();
                if (b == null || a == null) {
                    continue;
                }
                compared++;
                double drop = b - a;
                if (drop > tolerance + EPSILON) {
                    String figure = combined && metric.equals("line") ? "combined line" : metric;
                    drops.add(module + " " + figure + " fell " + String.format(java.util.Locale.ROOT, "%.2f", drop)
                            + " points");
                }
            }
        }
        if (compared == 0) {
            return new Condition(name, false, false, "No changed module was measured on both sides");
        }
        return drops.isEmpty()
                ? new Condition(name, true, true, "No changed module dropped")
                : new Condition(name, true, false, String.join("; ", drops));
    }

    private static Condition mutation(Report sweep, Set<String> changed, double minimum) {
        String name = "mutation-score";
        List<String> low = new ArrayList<>();
        int measured = 0;
        for (String module : changed.stream().sorted().toList()) {
            ModuleCoverage after = sweep.modules().get(module);
            if (after == null || after.mutation() == null) {
                continue;
            }
            measured++;
            if (after.mutation() < minimum - EPSILON) {
                low.add(module + " scores " + String.format(java.util.Locale.ROOT, "%.1f", after.mutation())
                        + " (below " + String.format(java.util.Locale.ROOT, "%.1f", minimum) + ", "
                        + after.newSurvivors() + " new survivors)");
            }
        }
        if (measured == 0) {
            return new Condition(name, false, false, "No changed module has a mutation score on this sweep");
        }
        return low.isEmpty()
                ? new Condition(name, true, true, "Every measured changed module scores at least " + minimum)
                : new Condition(name, true, false, String.join("; ", low));
    }

    private static Condition ratchet(Report base, Report sweep) {
        String name = "no-new-ratchet-debt";
        if (base == null) {
            return new Condition(name, false, false, "The baseline has no ratchet findings");
        }
        List<String> added = sweep.ratchetFindings().stream().filter(f -> !base.ratchetFindings().contains(f))
                .sorted().toList();
        return added.isEmpty()
                ? new Condition(name, true, true, "No new ratchet debt")
                : new Condition(name, true, false, "New ratchet debt: " + String.join(", ", added));
    }

    /** New findings of one kind; judged only when every instrument that finds them ran on both sides. */
    private static Condition newFindings(String name, String label, Report base, Report sweep,
            Set<String> needed, java.util.function.Function<Report, Set<String>> kind) {
        if (base == null || !base.instruments().containsAll(needed) || !sweep.instruments().containsAll(needed)) {
            return new Condition(name, false, false, "A " + label + " instrument did not run on both sides");
        }
        List<String> added = kind.apply(sweep).stream().filter(f -> !kind.apply(base).contains(f)).sorted().toList();
        return added.isEmpty()
                ? new Condition(name, true, true, "No new " + label)
                : new Condition(name, true, false, "New " + label + ": " + String.join(", ", added));
    }

    private static Condition red(Report sweep) {
        String name = "no-red-suite";
        return sweep.redSuites() == 0
                ? new Condition(name, true, true, "No suite is red")
                : new Condition(name, true, false, sweep.redSuites() + " suite(s) are red");
    }
}
