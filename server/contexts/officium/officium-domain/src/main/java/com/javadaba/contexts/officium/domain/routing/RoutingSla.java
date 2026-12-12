package com.javadaba.contexts.officium.domain.routing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The four differential metrics of a lockfile against a baseline, its parent or its anchor (card://JAVA-2608), and the
 * circuit breaker that rolls an active lockfile back. Only canonical tasks count: a local override (card://JAVA-2609)
 * runs another model than the lockfile names, so its outcome says nothing about the lockfile.
 *
 * <ul>
 * <li>{@code costSavings} (dC): {@code 1 - mean cost / baseline mean cost}, end-to-end per task.</li>
 * <li>{@code qualityRetention} (rho_Q): first-pass rate over the baseline's.</li>
 * <li>{@code p95Speedup} (S_L): the baseline's p95 latency over this one's.</li>
 * <li>{@code escalationRate} (E_rate): the share of tasks that escalated to a fallback or a stronger run.</li>
 * </ul>
 */
public final class RoutingSla {

    private RoutingSla() {
    }

    public record Metrics(int tasks, int baselineTasks, Double costSavings, Double qualityRetention,
            Double p95Speedup, double escalationRate) {
    }

    public static Metrics compare(Collection<TaskOutcome> current, Collection<TaskOutcome> baseline) {
        List<TaskOutcome> now = canonical(current);
        List<TaskOutcome> base = canonical(baseline);
        double escalations = now.isEmpty()
                ? 0
                : now.stream().filter(TaskOutcome::escalated).count() / (double) now.size();
        if (now.isEmpty() || base.isEmpty()) {
            return new Metrics(now.size(), base.size(), null, null, null, escalations);
        }
        double baseCost = mean(base, TaskOutcome::costUsd);
        double basePass = passRate(base);
        double nowP95 = p95(now);
        return new Metrics(now.size(), base.size(),
                baseCost == 0 ? null : 1 - mean(now, TaskOutcome::costUsd) / baseCost,
                basePass == 0 ? null : passRate(now) / basePass, nowP95 == 0 ? null : p95(base) / nowP95, escalations);
    }

    /** The breaker's verdict: roll back to the parent or not, and the cells whose first-pass rate fell. */
    public record Verdict(boolean rollback, Double qualityRetention, int window, Map<String, Double> regressingCells) {
    }

    /**
     * Rolls back an active lockfile whose quality retention against its parent fell by more than {@code threshold}
     * (3%) over the last {@code window} canonical tasks. Fewer tasks than the window decide nothing. The regressing
     * cells are those whose own first-pass rate fell below the parent's in the same cell, with by how much: the
     * calibration penalty the rollback applies to them.
     */
    public static Verdict breaker(List<TaskOutcome> active, Collection<TaskOutcome> parent, int window,
            double threshold) {
        List<TaskOutcome> canonical = canonical(active);
        if (canonical.size() < window) {
            return new Verdict(false, null, canonical.size(), Map.of());
        }
        List<TaskOutcome> recent = canonical.subList(canonical.size() - window, canonical.size());
        List<TaskOutcome> base = canonical(parent);
        double basePass = passRate(base);
        if (base.isEmpty() || basePass == 0) {
            return new Verdict(false, null, window, Map.of());
        }
        double retention = passRate(recent) / basePass;
        if (retention >= 1 - threshold) {
            return new Verdict(false, retention, window, Map.of());
        }
        Map<String, List<TaskOutcome>> nowByCell = byCell(recent);
        Map<String, List<TaskOutcome>> baseByCell = byCell(base);
        Map<String, Double> regressing = new TreeMap<>();
        nowByCell.forEach((cell, tasks) -> {
            List<TaskOutcome> before = baseByCell.get(cell);
            if (before != null) {
                double drop = passRate(before) - passRate(tasks);
                if (drop > 0) {
                    regressing.put(cell, Math.round(drop * 1e4) / 1e4);
                }
            }
        });
        return new Verdict(true, retention, window, regressing);
    }

    /** The calibration after a rollback: each regressing cell's executed model penalized by its drop. */
    public static Calibration penalize(Calibration calibration, Verdict verdict, List<TaskOutcome> active) {
        Calibration out = calibration;
        for (Map.Entry<String, Double> cell : verdict.regressingCells().entrySet()) {
            String model = canonical(active).stream().filter(t -> t.cell().equals(cell.getKey()))
                    .map(TaskOutcome::executedModel).reduce((a, b) -> b).orElse(null);
            if (model != null) {
                out = out.penalized(cell.getKey(), model, cell.getValue());
            }
        }
        return out;
    }

    private static List<TaskOutcome> canonical(Collection<TaskOutcome> tasks) {
        return tasks.stream().filter(TaskOutcome::canonical).toList();
    }

    private static Map<String, List<TaskOutcome>> byCell(List<TaskOutcome> tasks) {
        return tasks.stream()
                .collect(Collectors.groupingBy(TaskOutcome::cell, LinkedHashMap::new, Collectors.toList()));
    }

    private static double mean(List<TaskOutcome> tasks, java.util.function.ToDoubleFunction<TaskOutcome> f) {
        return tasks.stream().mapToDouble(f).average().orElse(0);
    }

    private static double passRate(Collection<TaskOutcome> tasks) {
        return tasks.isEmpty() ? 0 : tasks.stream().filter(TaskOutcome::passed).count() / (double) tasks.size();
    }

    /** The nearest-rank 95th percentile of end-to-end latency. */
    static double p95(List<TaskOutcome> tasks) {
        List<Double> sorted = new ArrayList<>(tasks.stream().map(TaskOutcome::latencyMs).sorted().toList());
        if (sorted.isEmpty()) {
            return 0;
        }
        int rank = (int) Math.ceil(0.95 * sorted.size());
        return sorted.get(Math.max(0, rank - 1));
    }
}
