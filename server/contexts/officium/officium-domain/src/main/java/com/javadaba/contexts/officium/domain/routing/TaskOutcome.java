package com.javadaba.contexts.officium.domain.routing;

/**
 * One real task run under a routing lockfile, end to end (card://JAVA-2608): its cost and latency summed over every
 * self-correction retry and fallback escalation until verification passed (never a single call's), whether it passed
 * on the first decision, whether it escalated, and the trace fields that keep overrides apart (card://JAVA-2609):
 * {@code profileVersion}, {@code matrixHash}, {@code targetModel}, {@code executedModel}, {@code override}.
 */
public record TaskOutcome(String profileVersion, String matrixHash, String cell, String targetModel,
        String executedModel, boolean override, double costUsd, double latencyMs, boolean passed, boolean escalated) {

    public TaskOutcome {
        if (costUsd < 0 || latencyMs < 0) {
            throw new IllegalArgumentException("cost and latency are non-negative");
        }
    }

    /** Whether this task counts toward its canonical profile's SLA: a local override never does. */
    public boolean canonical() {
        return !override;
    }
}
