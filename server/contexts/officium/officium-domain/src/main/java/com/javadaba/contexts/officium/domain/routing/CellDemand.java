package com.javadaba.contexts.officium.domain.routing;

import java.util.Objects;

/**
 * What one Role x Mod cell asks of a model (card://JAVA-2607): the tokens a run reads and writes, whether a person
 * waits on it, how much code, tool use and reasoning its quality is made of (weights summing to 1), its hard
 * requirements, the quality floor below which a model only multiplies spend in retries, and its complexity tier.
 * {@code key} is {@code role::mod}, {@code role::*} for the role's default.
 */
public record CellDemand(String key, long tIn, long tOut, Latency latency, Weights weights, Requirements requires,
        double qMin, Complexity complexity) {

    public enum Latency {
        /** A person waits on it: the time to the first token counts most. */
        INTERACTIVE,
        /** Nobody waits: the whole completion time counts. */
        BACKGROUND
    }

    public enum Complexity {
        LOW, MEDIUM, HIGH
    }

    public record Weights(double code, double tool, double reason) {

        public Weights {
            if (code < 0 || tool < 0 || reason < 0 || Math.abs(code + tool + reason - 1) > 1e-6) {
                throw new IllegalArgumentException("quality weights are non-negative and sum to 1");
            }
        }
    }

    public record Requirements(boolean strictJson, boolean tools, int minContext, boolean promptCaching) {

        public static final Requirements NONE = new Requirements(false, false, 0, false);

        /** Whether {@code model} meets every requirement. */
        public boolean metBy(ModelProfile.Capabilities model) {
            return (!strictJson || model.strictJson()) && (!tools || model.tools())
                    && model.maxContext() >= minContext && (!promptCaching || model.promptCaching());
        }
    }

    public CellDemand {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(latency, "latency");
        Objects.requireNonNull(weights, "weights");
        Objects.requireNonNull(requires, "requires");
        Objects.requireNonNull(complexity, "complexity");
        if (!key.matches("[a-z0-9-]+::([a-z0-9-]+|\\*)")) {
            throw new IllegalArgumentException("a cell key is role::mod or role::*: " + key);
        }
        if (tIn < 0 || tOut < 0 || !(qMin >= 0 && qMin <= 1)) {
            throw new IllegalArgumentException(key + ": token volumes are non-negative and qMin is in [0, 1]");
        }
    }

    /** The cell's contextual quality of a model: its priors weighted by what the cell is made of. */
    public double quality(ModelProfile model) {
        return weights.code() * model.qCode() + weights.tool() * model.qTool() + weights.reason() * model.qReason();
    }

    /** USD per run: input at the input price, output (with the hidden reasoning it brings) at the output price. */
    public double cost(ModelProfile model) {
        return (tIn * model.pIn() + tOut * (1 + model.kThink()) * model.pOut()) / 1_000_000d;
    }

    /**
     * Milliseconds per run: the first token, then the output (and its hidden reasoning) at the model's sustained
     * speed. An interactive cell counts the first token three times: a person waits on it.
     */
    public double latency(ModelProfile model) {
        double first = latency == Latency.INTERACTIVE ? 3 * model.ttftMs() : model.ttftMs();
        return first + 1000d * tOut * (1 + model.kThink()) / model.tps();
    }
}
