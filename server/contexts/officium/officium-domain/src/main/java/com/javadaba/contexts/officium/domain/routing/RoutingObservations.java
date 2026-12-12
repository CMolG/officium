package com.javadaba.contexts.officium.domain.routing;

import com.javadaba.contexts.officium.domain.PhaseRun;
import com.javadaba.contexts.officium.domain.ReviewOutcome;
import com.javadaba.contexts.officium.domain.Status;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Our own runs as calibration evidence (card://JAVA-2608). A phase run that took a card into Review names the role,
 * the model that executed it and its mods; the first review decision after it says whether it passed on the first
 * pass. Each such run counts once for {@code role::*} and once for every {@code role::mod} it mounted, under the model
 * that really ran (a relaunched run's {@code executedModel}, else the configured one). A run no review has decided yet
 * counts for nothing.
 */
public final class RoutingObservations {

    private RoutingObservations() {
    }

    public static Calibration calibrate(List<PhaseRun> runs, List<ReviewOutcome> outcomes, double priorStrength) {
        Map<UUID, List<ReviewOutcome>> byCard = outcomes.stream()
                .collect(Collectors.groupingBy(ReviewOutcome::cardId));
        Map<String, long[]> counts = new HashMap<>();
        for (PhaseRun run : runs) {
            if (run.to() != Status.REVIEW || run.role() == null) {
                continue;
            }
            String model = run.executedModel() != null ? run.executedModel() : run.model();
            if (model == null) {
                continue;
            }
            Optional<ReviewOutcome> decided = byCard.getOrDefault(run.cardId(), List.of()).stream()
                    .filter(o -> !o.at().isBefore(run.at())).min(Comparator.comparing(ReviewOutcome::at));
            if (decided.isEmpty()) {
                continue;
            }
            boolean passed = decided.get().verdict() == ReviewOutcome.Verdict.APPROVED;
            for (String cell : cellsOf(run)) {
                long[] c = counts.computeIfAbsent(Calibration.key(cell, model), k -> new long[2]);
                c[0]++;
                if (passed) {
                    c[1]++;
                }
            }
        }
        Map<String, Calibration.Observed> observed = new HashMap<>();
        counts.forEach((key, c) -> observed.put(key, new Calibration.Observed(c[0], c[1], 0)));
        return new Calibration(priorStrength, observed);
    }

    /** {@code role::*} and {@code role::mod} for each mod the run mounted (comma- or space-separated). */
    static List<String> cellsOf(PhaseRun run) {
        String mods = run.mods() == null ? "" : run.mods();
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(run.role() + "::*"),
                Arrays.stream(mods.split("[,\\s]+")).map(String::strip).filter(m -> m.matches("[a-z0-9-]+"))
                        .map(m -> run.role() + "::" + m))
                .distinct().toList();
    }
}
