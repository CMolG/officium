package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/** The measured state of one commit's tree. A tree has at most one live (running or completed) snapshot. */
public record SystemaSnapshot(UUID id, UUID projectId, String ref, String tree, Status status, String formulaVersion,
        String rubricVersion, String machine, long tokens, int minutes, String failureReason, Instant startedAt,
        Instant finishedAt) {

    public enum Status {
        RUNNING, COMPLETED, FAILED
    }
}
