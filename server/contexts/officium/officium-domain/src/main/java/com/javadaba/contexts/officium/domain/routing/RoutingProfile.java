package com.javadaba.contexts.officium.domain.routing;

import java.util.Comparator;
import java.util.Locale;

/**
 * The four routing profiles (card://JAVA-2607) and the rule each ranks a cell's candidates by. Every profile starts
 * from the same feasible set (hard requirements met, quality at or above the cell's floor); they differ only in what
 * they trade.
 *
 * <ul>
 * <li>{@code eco}: the most quality per unit of cost and (a little) latency, {@code Q^2 / (C * L^0.3)}, a thinking
 * model's hidden tokens penalized once more by {@code 1 + 2k}.</li>
 * <li>{@code standard}: {@code wq Q - wc C^ - wl L^} on the normalized cost and latency, the weights moving toward
 * quality as the cell's complexity grows and toward latency when a person waits.</li>
 * <li>{@code quality}: the highest quality; cost, then latency, break a tie closer than 0.015.</li>
 * <li>{@code speed}: the lowest latency among models with strict JSON; cost is ignored.</li>
 * </ul>
 */
public enum RoutingProfile {
    ECO, STANDARD, QUALITY, SPEED;

    static final double ALPHA = 2.0;
    static final double BETA = 0.3;
    static final double THINK_PENALTY = 2.0;
    static final double QUALITY_TIE = 0.015;
    private static final double EPSILON = 1e-9;

    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RoutingProfile fromWire(String wire) {
        return valueOf(wire.strip().toUpperCase(Locale.ROOT));
    }

    /** Whether this profile admits the model at all, beyond the cell's own requirements. */
    boolean admits(Candidate candidate) {
        return this != SPEED || candidate.model().capabilities().strictJson();
    }

    /** The profile's utility of a normalized candidate for the cell; higher is better. */
    public double utility(CellDemand cell, Candidate c) {
        return switch (this) {
            case ECO -> Math.pow(c.quality(), ALPHA)
                    / ((c.cost() + EPSILON) * Math.pow(c.latency() + 1, BETA)
                            * (1 + THINK_PENALTY * c.model().kThink()));
            case STANDARD -> {
                double[] w = standardWeights(cell);
                yield w[0] * c.quality() - w[1] * c.costHat() - w[2] * c.latencyHat();
            }
            case QUALITY -> c.quality();
            case SPEED -> -c.latency();
        };
    }

    /** {@code (wq, wc, wl)} for a cell: complexity moves weight to quality, a waiting person to latency. */
    static double[] standardWeights(CellDemand cell) {
        double[] w = switch (cell.complexity()) {
            case LOW -> new double[]{0.40, 0.35, 0.25};
            case MEDIUM -> new double[]{0.55, 0.25, 0.20};
            case HIGH -> new double[]{0.70, 0.15, 0.15};
        };
        if (cell.latency() == CellDemand.Latency.INTERACTIVE) {
            w[1] -= 0.05;
            w[2] += 0.05;
        }
        return w;
    }

    /**
     * The order this profile ranks candidates in, best first, given the best quality among them. Quality puts every
     * candidate within 0.015 of the best in a first tier ranked by cost, then latency; the rest follow by quality.
     * Every other profile ranks by utility and breaks an exact tie by cost. The id ends every tie, so the ranking is
     * deterministic (and the comparator transitive, which a pairwise near-tie rule is not).
     */
    Comparator<Candidate> ranking(CellDemand cell, double bestQuality) {
        Comparator<Candidate> byId = Comparator.comparing(c -> c.model().id());
        if (this == QUALITY) {
            return Comparator.<Candidate>comparingInt(c -> c.quality() >= bestQuality - QUALITY_TIE ? 0 : 1)
                    .thenComparingDouble(c -> c.quality() >= bestQuality - QUALITY_TIE ? c.cost() : -c.quality())
                    .thenComparingDouble(c -> c.quality() >= bestQuality - QUALITY_TIE ? c.latency() : c.cost())
                    .thenComparing(byId);
        }
        return Comparator.<Candidate>comparingDouble(c -> -utility(cell, c))
                .thenComparingDouble(Candidate::cost).thenComparing(byId);
    }
}
