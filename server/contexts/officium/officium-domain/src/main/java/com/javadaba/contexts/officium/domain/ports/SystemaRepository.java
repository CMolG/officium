package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.SystemaArtifact;
import com.javadaba.contexts.officium.domain.SystemaBranch;
import com.javadaba.contexts.officium.domain.SystemaDomainResult;
import com.javadaba.contexts.officium.domain.SystemaSnapshot;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Systema's branches, snapshots, domain results and artifacts (card://JAVA-1601). */
public interface SystemaRepository {

    /** {@code false} when the project already has a branch of that name. */
    boolean insertBranch(SystemaBranch branch);

    Optional<SystemaBranch> findBranch(UUID projectId, String name);

    List<SystemaBranch> listBranches(UUID projectId);

    void closeBranch(UUID projectId, String name, SystemaBranch.Status status, Instant at);

    /** Closes a branch as merged, remembering the commit and tree it landed as. */
    void closeMerged(UUID projectId, String name, Instant at, String mergeCommit, String mergeTree);

    /** Remembers a branch's last sweep: its snapshot, the baseline ref and the baseline's snapshot (null if none). */
    void recordSweep(UUID projectId, String name, UUID sweepId, String sweepBaseRef, UUID sweepBaseSnapshotId);

    /** Remembers the advisory gate of the branch's last sweep, as JSON, and the modules it judged as changed. */
    void recordGate(UUID projectId, String name, String gateJson, String changedModulesJson);

    /** {@code false} when the tree already has a live (running or completed) snapshot. */
    boolean insertSnapshot(SystemaSnapshot snapshot);

    Optional<SystemaSnapshot> findSnapshot(UUID projectId, UUID id);

    /** The live snapshot of a tree: completed wins over running. */
    Optional<SystemaSnapshot> findLiveByTree(UUID projectId, String tree);

    Optional<SystemaSnapshot> findLatestCompletedByTree(UUID projectId, String tree);

    /** Newest first. */
    List<SystemaSnapshot> listSnapshots(UUID projectId, int limit);

    /** One-way transition out of RUNNING; {@code false} when the snapshot was not running. */
    boolean finishSnapshot(UUID projectId, UUID id, SystemaSnapshot.Status status, String failureReason, long tokens,
            int minutes, Instant at);

    void upsertDomainResult(SystemaDomainResult result);

    List<SystemaDomainResult> domainResults(UUID snapshotId);

    void upsertArtifact(SystemaArtifact artifact);

    List<SystemaArtifact> artifacts(UUID snapshotId);
}
