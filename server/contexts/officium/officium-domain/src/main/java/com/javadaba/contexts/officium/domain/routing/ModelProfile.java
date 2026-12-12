package com.javadaba.contexts.officium.domain.routing;

import java.util.Objects;

/**
 * One model as the routing engine sees it (card://JAVA-2607): its disaggregated quality priors in [0, 1] (code from
 * code boards, tool use from agentic tool-use boards, reasoning from Arena Elo and LiveBench; ingest.mjs names them),
 * its measured speed (time to first token in ms, sustained output tokens per second), its prices (USD per million
 * input and output tokens), its hidden-reasoning multiplier {@code kThink} (0 for a model that does not think aloud)
 * and its hard capabilities. {@code provisional}: the figures are tier priors nobody has measured yet, so a lockfile
 * that routes to it never leaves {@code candidate}.
 */
public record ModelProfile(String id, String provider, double qCode, double qTool, double qReason, double ttftMs,
        double tps, double pIn, double pOut, double kThink, Capabilities capabilities, boolean provisional) {

    /** What a model can do, which a cell may require. */
    public record Capabilities(boolean strictJson, boolean tools, int maxContext, boolean promptCaching) {
    }

    public ModelProfile {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(capabilities, "capabilities");
        for (double q : new double[]{qCode, qTool, qReason}) {
            if (!(q >= 0 && q <= 1)) {
                throw new IllegalArgumentException(id + ": a quality prior is in [0, 1]");
            }
        }
        if (!(ttftMs >= 0) || !(tps > 0) || !(pIn >= 0) || !(pOut >= 0) || !(kThink >= 0)) {
            throw new IllegalArgumentException(id + ": speed, prices and kThink are non-negative, tps positive");
        }
    }

    /** A local model costs nothing per token (card://JAVA-2609). */
    public boolean free() {
        return pIn == 0 && pOut == 0;
    }

    /** The same model with its quality replaced, as calibration does. */
    public ModelProfile withQuality(double code, double tool, double reason) {
        return new ModelProfile(id, provider, code, tool, reason, ttftMs, tps, pIn, pOut, kThink, capabilities,
                provisional);
    }
}
