package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A person's request to sweep a control branch from Systema (card://JAVA-1615). One is pending (queued or running) per
 * branch at a time; a loop or an agent window takes it, and the sweep that lands completes it.
 */
public record SystemaSweepRequest(UUID id, UUID projectId, String branch, State state, RunnerKind runnerKind,
        String runnerRef, String requestedBy, Instant requestedAt, Instant startedAt, Instant finishedAt,
        String failureReason, UUID sweepId) {

    /** The longest failure reason kept. */
    public static final int REASON_MAX = 500;

    public enum State {
        QUEUED, RUNNING, DONE, FAILED;

        public boolean pending() {
            return this == QUEUED || this == RUNNING;
        }
    }

    public enum RunnerKind {
        LOOP, WINDOW
    }

    public static SystemaSweepRequest queued(UUID projectId, String branch, String requestedBy, Instant at) {
        return new SystemaSweepRequest(UUID.randomUUID(), projectId, branch, State.QUEUED, null, null, requestedBy, at,
                null, null, null, null);
    }

    public static String boundedReason(String reason) {
        String text = reason == null ? "" : reason.strip();
        return text.length() <= REASON_MAX ? text : text.substring(0, REASON_MAX);
    }
}
