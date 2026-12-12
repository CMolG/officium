package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A control branch Systema watches: its base ref and the tree that base points at (card://JAVA-1601). The sweep
 * fields (card://JAVA-1602) name its last sweep snapshot, the baseline that sweep compared against, and, once merged,
 * the commit and tree it landed as; all null until they happen. The gate (card://JAVA-1604) is the advisory verdict of
 * that sweep, as JSON, with the modules the sweep judged as changed.
 */
public record SystemaBranch(UUID id, UUID projectId, String name, String baseRef, String baseTree, Status status,
        Instant openedAt, Instant closedAt, UUID lastSweepId, String sweepBaseRef, UUID sweepBaseSnapshotId,
        String mergeCommit, String mergeTree, String gateJson, String changedModulesJson) {

    public SystemaBranch(UUID id, UUID projectId, String name, String baseRef, String baseTree, Status status,
            Instant openedAt, Instant closedAt) {
        this(id, projectId, name, baseRef, baseTree, status, openedAt, closedAt, null, null, null, null, null, null,
                null);
    }

    public SystemaBranch(UUID id, UUID projectId, String name, String baseRef, String baseTree, Status status,
            Instant openedAt, Instant closedAt, UUID lastSweepId, String sweepBaseRef, UUID sweepBaseSnapshotId,
            String mergeCommit, String mergeTree) {
        this(id, projectId, name, baseRef, baseTree, status, openedAt, closedAt, lastSweepId, sweepBaseRef,
                sweepBaseSnapshotId, mergeCommit, mergeTree, null, null);
    }

    public enum Status {
        OPEN, MERGED, ABANDONED
    }
}
