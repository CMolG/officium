package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.SystemaSweepRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Systema's sweep requests, one pending per (project, branch) (card://JAVA-1615). */
public interface SystemaSweepRequests {

    /** The branch's pending request when there is one, else a new queued request. */
    SystemaSweepRequest enqueue(UUID projectId, String branch, String requestedBy, Instant at);

    Optional<SystemaSweepRequest> find(UUID projectId, UUID id);

    /** Conditional QUEUED to RUNNING: {@code false} when another runner took it first or it is not queued. */
    boolean claim(UUID projectId, UUID id, SystemaSweepRequest.RunnerKind kind, String runnerRef, Instant at);

    /** Marks the branch's pending request DONE with the sweep that landed; empty when none was pending. */
    Optional<SystemaSweepRequest> complete(UUID projectId, String branch, UUID sweepId, Instant at);

    /** The recorded sweep and its advisory gate, written together with the request's completion. */
    record Verdict(UUID sweepId, String baseRef, UUID baseSnapshotId, String gateJson, String changedModulesJson) {
    }

    /** Records a verdict only for the matching pending request and branch, atomically. */
    boolean recordVerdict(UUID projectId, String branch, UUID requestId, Verdict verdict, Instant at);

    /** One-way transition out of a pending state; {@code false} when the request was no longer pending. */
    boolean fail(UUID projectId, UUID id, String reason, Instant at);

    /** Fails every pending request that has gone stale. Returns how many. */
    int expire(UUID projectId, Instant queuedBefore, Instant runningBefore, Instant at);

    /** Fails the running requests a runner held; returns how many. */
    int failRunning(UUID projectId, SystemaSweepRequest.RunnerKind kind, String runnerRef, String reason, Instant at);

    /** The newest request of each branch of the project. */
    List<SystemaSweepRequest> latestPerBranch(UUID projectId);

    /** Pending requests of the project, oldest first. */
    List<SystemaSweepRequest> pending(UUID projectId);
}
