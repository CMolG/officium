package com.javadaba.contexts.officium.domain.routing;

/**
 * A model scored for one cell (card://JAVA-2607): its contextual quality, its effective cost (USD per run) and
 * latency (ms per run), and both log-normalized to [0, 1] over the candidates they were compared with.
 */
public record Candidate(ModelProfile model, double quality, double cost, double latency, double costHat,
        double latencyHat) {

    static Candidate of(CellDemand cell, ModelProfile model) {
        return of(cell, model, cell.quality(model));
    }

    static Candidate of(CellDemand cell, ModelProfile model, double quality) {
        return new Candidate(model, quality, cell.cost(model), cell.latency(model), 0, 0);
    }

    Candidate normalized(double costHat, double latencyHat) {
        return new Candidate(model, quality, cost, latency, costHat, latencyHat);
    }

    /**
     * Strict dominance: at least as good on quality, cost and latency, and better on one. A dominated model is never
     * the best choice for any profile.
     */
    boolean dominates(Candidate other) {
        boolean noWorse = quality >= other.quality && cost <= other.cost && latency <= other.latency;
        boolean better = quality > other.quality || cost < other.cost || latency < other.latency;
        return noWorse && better;
    }
}
