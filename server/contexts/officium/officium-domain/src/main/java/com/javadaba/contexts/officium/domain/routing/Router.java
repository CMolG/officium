package com.javadaba.contexts.officium.domain.routing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * The routing optimizer (card://JAVA-2607): for one cell and one profile, the model to run and the two to fall back
 * to. Three steps, as the spec orders them:
 * <ol>
 * <li>Hard filter: the cell's requirements, its quality floor and the profile's own (speed needs strict JSON).</li>
 * <li>Pareto pruning: a model another one beats on quality, cost and latency at once is dropped.</li>
 * <li>Log normalization of cost and latency to [0, 1] over the frontier, and the profile's utility.</li>
 * </ol>
 * The primary comes from the frontier. The fallbacks are the next best feasible models, another provider first, so an
 * outage of one provider does not take the whole chain down. A cell no model can serve is {@code blocked}.
 */
public final class Router {

    public static final int FALLBACKS = 2;
    private static final double EPSILON = 1e-9;

    private Router() {
    }

    /** The routing of one cell: {@code primary} and {@code fallbacks}, or blocked with the reason. */
    public record Route(String cell, RoutingProfile profile, Optional<Candidate> primary, List<Candidate> fallbacks,
            List<Candidate> frontier, String blockedBecause) {

        public boolean blocked() {
            return primary.isEmpty();
        }
    }

    public static Route route(CellDemand cell, RoutingProfile profile, Collection<ModelProfile> models) {
        return route(cell, profile, models, Calibration.NONE);
    }

    /** As {@link #route(CellDemand, RoutingProfile, Collection)}, each model's quality calibrated by our own runs. */
    public static Route route(CellDemand cell, RoutingProfile profile, Collection<ModelProfile> models,
            Calibration calibration) {
        List<Candidate> feasible = models.stream()
                .filter(m -> cell.requires().metBy(m.capabilities()))
                .map(m -> Candidate.of(cell, m, calibration.quality(cell, m)))
                .filter(c -> c.quality() >= cell.qMin())
                .filter(profile::admits)
                .toList();
        if (feasible.isEmpty()) {
            return new Route(cell.key(), profile, Optional.empty(), List.of(), List.of(), models.isEmpty()
                    ? "no model is registered"
                    : "no model meets the cell's requirements at quality " + cell.qMin()
                            + (profile == RoutingProfile.SPEED ? " with strict JSON" : ""));
        }
        List<Candidate> frontier = normalize(frontier(feasible));
        double best = frontier.stream().mapToDouble(Candidate::quality).max().orElseThrow();
        Candidate primary = frontier.stream().sorted(profile.ranking(cell, best)).findFirst().orElseThrow();
        List<Candidate> rest = normalize(feasible, frontier).stream()
                .filter(c -> !c.model().id().equals(primary.model().id()))
                .sorted(profile.ranking(cell, best)).toList();
        return new Route(cell.key(), profile, Optional.of(primary), fallbacks(primary, rest), frontier, null);
    }

    /** The models no other feasible model strictly dominates. */
    static List<Candidate> frontier(List<Candidate> feasible) {
        return feasible.stream().filter(c -> feasible.stream().noneMatch(o -> o.dominates(c))).toList();
    }

    /** Cost and latency log-normalized to [0, 1] over the candidates themselves. */
    static List<Candidate> normalize(List<Candidate> candidates) {
        return normalize(candidates, candidates);
    }

    /** Cost and latency log-normalized over {@code scale}, clamped to [0, 1]: a model outside it sits at an end. */
    static List<Candidate> normalize(List<Candidate> candidates, List<Candidate> scale) {
        double cLo = scale.stream().mapToDouble(c -> Math.log(c.cost() + EPSILON)).min().orElse(0);
        double cHi = scale.stream().mapToDouble(c -> Math.log(c.cost() + EPSILON)).max().orElse(0);
        double lLo = scale.stream().mapToDouble(c -> Math.log(c.latency() + EPSILON)).min().orElse(0);
        double lHi = scale.stream().mapToDouble(c -> Math.log(c.latency() + EPSILON)).max().orElse(0);
        return candidates.stream().map(c -> c.normalized(unit(Math.log(c.cost() + EPSILON), cLo, cHi),
                unit(Math.log(c.latency() + EPSILON), lLo, lHi))).toList();
    }

    static double unit(double value, double lo, double hi) {
        if (!(hi - lo > 1e-12)) {
            return 0;
        }
        return Math.max(0, Math.min(1, (value - lo) / (hi - lo)));
    }

    /** Up to {@link #FALLBACKS} models after the primary, another provider first, in the profile's order. */
    static List<Candidate> fallbacks(Candidate primary, List<Candidate> ranked) {
        List<Candidate> chosen = new ArrayList<>();
        List<String> providers = new ArrayList<>(List.of(primary.model().provider()));
        for (Candidate c : ranked) {
            if (chosen.size() < FALLBACKS && !providers.contains(c.model().provider())) {
                chosen.add(c);
                providers.add(c.model().provider());
            }
        }
        for (Candidate c : ranked) {
            if (chosen.size() < FALLBACKS && !chosen.contains(c)) {
                chosen.add(c);
            }
        }
        return List.copyOf(chosen);
    }
}
