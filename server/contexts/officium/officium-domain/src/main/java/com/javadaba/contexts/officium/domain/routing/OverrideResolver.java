package com.javadaba.contexts.officium.domain.routing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Local overrides of a canonical lockfile on one machine (card://JAVA-2609). A lockfile is never copied per user: a
 * machine that lacks a cell's primary and every fallback gets an override, resolved against what it has.
 * <ol>
 * <li>Viability: the available models that meet the cell's hard requirements. None is {@code blocked}, with what to
 * set up.</li>
 * <li>Asymmetric distance to the canonical target {@code m*}: only a quality deficit and a cost or latency excess
 * count, so a model better than the target on every axis is at distance 0.
 * {@code D = sqrt(sum_i w_i max(0, Q_i(m*) - Q_i(m))^2 + wC max(0, C^(m) - C^(m*))^2 + wL max(0, L^(m) - L^(m*))^2)},
 * the cost and latency normalized over the viable models and the target. A tie goes to the profile's utility.</li>
 * <li>Below the cell's floor the nearest model is still assigned, flagged {@code degradedQuality}, so the runtime
 * can raise its verification budget or ask a person before a destructive action.</li>
 * </ol>
 */
public final class OverrideResolver {

    private OverrideResolver() {
    }

    /** One cell's resolution on this machine. {@code override}: the executed model is not the lockfile's. */
    public record Resolved(String cell, String target, String executed, boolean override, Double distance,
            boolean degradedQuality, String blockedBecause) {
    }

    /** What the overrides cost, and the one missing provider that would resolve most of them. */
    public record Diagnostics(int overridden, int degraded, int blocked, String missingProvider, double resolvesShare) {
    }

    public record Overrides(String baseMatrixHash, String inventoryHash, Map<String, Resolved> cells,
            Diagnostics diagnostics) {
    }

    /** {@code wC} and {@code wL}: eco minds cost, quality minds neither, speed minds latency, standard both. */
    static double[] profileWeights(RoutingProfile profile) {
        return switch (profile) {
            case ECO -> new double[]{1.0, 0.1};
            case STANDARD -> new double[]{0.5, 0.5};
            case QUALITY -> new double[]{0.0, 0.0};
            case SPEED -> new double[]{0.0, 1.0};
        };
    }

    public static Overrides resolve(RoutingLockfile lockfile, Collection<CellDemand> cells,
            Collection<ModelProfile> registry, LocalInventory inventory) {
        Map<String, ModelProfile> known = registry.stream()
                .collect(Collectors.toMap(ModelProfile::id, m -> m, (a, b) -> a, TreeMap::new));
        List<ModelProfile> available = inventory.models(known.values());
        Map<String, Resolved> out = new TreeMap<>();
        for (CellDemand cell : cells) {
            RoutingLockfile.Cell routed = lockfile.cells().get(cell.key());
            if (routed == null || routed.blocked()) {
                continue;
            }
            Optional<String> present = java.util.stream.Stream.concat(java.util.stream.Stream.of(routed.primary()),
                    routed.fallbacks().stream()).filter(id -> available.stream().anyMatch(m -> m.id().equals(id)))
                    .findFirst();
            if (present.isPresent()) {
                // The primary or one of the lockfile's own fallbacks: canonical routing, not an override.
                out.put(cell.key(),
                        new Resolved(cell.key(), routed.primary(), present.get(), false, null, false, null));
                continue;
            }
            out.put(cell.key(), nearest(cell, lockfile.profile(), known.get(routed.primary()), available));
        }
        return new Overrides(lockfile.matrixHash(), inventory.hash(), out, diagnose(out, lockfile, known, inventory));
    }

    static Resolved nearest(CellDemand cell, RoutingProfile profile, ModelProfile target,
            List<ModelProfile> available) {
        List<ModelProfile> viable = available.stream().filter(m -> cell.requires().metBy(m.capabilities())).toList();
        if (viable.isEmpty() || target == null) {
            return new Resolved(cell.key(), target == null ? null : target.id(), null, true, null, false,
                    "no model on this machine meets " + cell.requires() + ": configure a provider key or a local "
                            + "model that does");
        }
        List<ModelProfile> scale = new ArrayList<>(viable);
        scale.add(target);
        List<Candidate> normalized = Router.normalize(scale.stream().map(m -> Candidate.of(cell, m)).toList());
        Map<String, Candidate> byId = new LinkedHashMap<>();
        normalized.forEach(c -> byId.putIfAbsent(c.model().id(), c));
        Candidate t = byId.get(target.id());
        double[] w = profileWeights(profile);
        Comparator<ModelProfile> order = Comparator
                .<ModelProfile>comparingDouble(m -> distance(cell, target, m, t, byId, w))
                .thenComparing(m -> -profile.utility(cell, byId.get(m.id())))
                .thenComparing(ModelProfile::id);
        ModelProfile chosen = viable.stream().min(order).orElseThrow();
        double d = distance(cell, target, chosen, t, byId, w);
        return new Resolved(cell.key(), target.id(), chosen.id(), true, Math.round(d * 1e6) / 1e6,
                cell.quality(chosen) < cell.qMin(), null);
    }

    /** The asymmetric distance from {@code target}: deficits and excesses only. */
    static double distance(CellDemand cell, ModelProfile target, ModelProfile m, Candidate t,
            Map<String, Candidate> byId, double[] w) {
        Candidate c = byId.get(m.id());
        CellDemand.Weights q = cell.weights();
        double sum = q.code() * sq(target.qCode() - m.qCode()) + q.tool() * sq(target.qTool() - m.qTool())
                + q.reason() * sq(target.qReason() - m.qReason())
                + w[0] * sq(c.costHat() - t.costHat()) + w[1] * sq(c.latencyHat() - t.latencyHat());
        return Math.sqrt(sum);
    }

    private static double sq(double excess) {
        double e = Math.max(0, excess);
        return e * e;
    }

    /**
     * The provider whose models, once configured, would serve the largest share of the overridden cells (as their
     * primary or a fallback). Named when it would resolve more than none of them; flagged in the share.
     */
    static Diagnostics diagnose(Map<String, Resolved> out, RoutingLockfile lockfile, Map<String, ModelProfile> known,
            LocalInventory inventory) {
        List<Resolved> overridden = out.values().stream().filter(Resolved::override).toList();
        Map<String, Integer> resolvedBy = new TreeMap<>();
        for (Resolved r : overridden) {
            RoutingLockfile.Cell routed = lockfile.cells().get(r.cell());
            java.util.stream.Stream.concat(java.util.stream.Stream.of(routed.primary()), routed.fallbacks().stream())
                    .map(known::get).filter(java.util.Objects::nonNull).map(ModelProfile::provider).distinct()
                    .filter(p -> !inventory.providers().contains(p)).forEach(p -> resolvedBy.merge(p, 1, Integer::sum));
        }
        Map.Entry<String, Integer> best = resolvedBy.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, Integer> e) -> -e.getValue())
                        .thenComparing(Map.Entry::getKey))
                .findFirst().orElse(null);
        int degraded = (int) out.values().stream().filter(Resolved::degradedQuality).count();
        int blocked = (int) out.values().stream().filter(r -> r.blockedBecause() != null).count();
        double share = best == null || overridden.isEmpty() ? 0 : best.getValue() / (double) overridden.size();
        return new Diagnostics(overridden.size(), degraded, blocked, best == null ? null : best.getKey(), share);
    }
}
