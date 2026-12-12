package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.SystemaArtifact;
import com.javadaba.contexts.officium.domain.SystemaBranch;
import com.javadaba.contexts.officium.domain.SystemaGate;
import com.javadaba.contexts.officium.domain.SystemaComparison;
import com.javadaba.contexts.officium.domain.SystemaComparison.Finding;
import com.javadaba.contexts.officium.domain.SystemaDomainResult;
import com.javadaba.contexts.officium.domain.SystemaScore;
import com.javadaba.contexts.officium.domain.SystemaScore.Modifier;
import com.javadaba.contexts.officium.domain.SystemaScore.SubMetric;
import com.javadaba.contexts.officium.domain.SystemaSnapshot;
import com.javadaba.contexts.officium.domain.ports.SystemaRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * Systema's control branches and snapshots (card://JAVA-1601). Officium never runs a judge: a client
 * (the {@code systema} skill) measures and submits sub-metrics, and the score is computed HERE from the
 * server's rubric; a submitted total is refused.
 */
@ApplicationScoped
public class SystemaService {

    public static final int MAX_ARTIFACT_BYTES = 1024 * 1024;
    public static final int MAX_ARTIFACTS = 8;
    public static final int DEFAULT_SNAPSHOTS = 20;
    static final String SECURITY = "security";

    private final SystemaRepository repository;
    private final ProjectAccessGuard guard;
    private final StorageQuotaService quota;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final SystemaVerdicts verdicts;
    /** Ends the branch's pending Run sweep request when a sweep is recorded (JAVA-1615); null in bare unit tests. */
    @Inject
    SystemaSweepService sweeps;

    @Inject
    public SystemaService(SystemaRepository repository, ProjectAccessGuard guard, StorageQuotaService quota,
            ObjectMapper mapper) {
        this(repository, guard, quota, mapper, Clock.systemUTC());
    }

    SystemaService(SystemaRepository repository, ProjectAccessGuard guard, StorageQuotaService quota,
            ObjectMapper mapper, Clock clock) {
        this.repository = repository;
        this.guard = guard;
        this.quota = quota;
        this.mapper = mapper;
        this.clock = clock;
        this.verdicts = new SystemaVerdicts(repository, mapper);
    }

    /** One domain a client measured: sub-metrics and modifiers, never a total. */
    public record DomainSubmission(String domain, List<SubMetric> subMetrics, List<Modifier> modifiers,
            List<?> highlights, List<?> insights, Object total, List<Finding> findings) {

        public DomainSubmission(String domain, List<SubMetric> subMetrics, List<Modifier> modifiers,
                List<?> highlights, List<?> insights, Object total) {
            this(domain, subMetrics, modifiers, highlights, insights, total, null);
        }
    }

    public record ArtifactSubmission(String kind, String content) {
    }

    public record Started(SystemaSnapshot snapshot, boolean reused) {
    }

    public record SnapshotView(SystemaSnapshot snapshot, List<SystemaDomainResult> results,
            List<SystemaArtifact> artifacts) {
    }

    // ---- branches ----

    /** Idempotent on (project, name): a second open returns the branch already there. */
    public SystemaBranch openBranch(UUID accountId, UUID projectId, String name, String baseRef, String baseTree) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        require(name, "name");
        require(baseRef, "baseRef");
        require(baseTree, "baseTree");
        SystemaBranch branch = new SystemaBranch(UUID.randomUUID(), projectId, name, baseRef, baseTree,
                SystemaBranch.Status.OPEN, Instant.now(clock), null);
        repository.insertBranch(branch);
        return repository.findBranch(projectId, name).orElse(branch);
    }

    public List<SystemaBranch> listBranches(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return repository.listBranches(projectId);
    }

    public SystemaBranch getBranch(UUID accountId, UUID projectId, String name) {
        guard.requireAccess(projectId, accountId);
        return repository.findBranch(projectId, name).orElseThrow(
                () -> OfficiumException.notFound("branch_not_found", "No Systema branch named " + name));
    }

    public SystemaBranch closeBranch(UUID accountId, UUID projectId, String name, String status) {
        return closeBranch(accountId, projectId, name, status, null, null);
    }

    /** A merged close may carry the commit and tree the branch landed as; the history reads them. */
    public SystemaBranch closeBranch(UUID accountId, UUID projectId, String name, String status, String mergeCommit,
            String mergeTree) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        SystemaBranch.Status to = switch (String.valueOf(status).toLowerCase(java.util.Locale.ROOT)) {
            case "merged" -> SystemaBranch.Status.MERGED;
            case "abandoned" -> SystemaBranch.Status.ABANDONED;
            default -> throw OfficiumException.badRequest("invalid_status", "status is merged or abandoned");
        };
        getBranch(accountId, projectId, name);
        if (to == SystemaBranch.Status.MERGED && mergeCommit != null && !mergeCommit.isBlank()) {
            repository.closeMerged(projectId, name, Instant.now(clock), mergeCommit, mergeTree);
        } else {
            repository.closeBranch(projectId, name, to, Instant.now(clock));
        }
        return getBranch(accountId, projectId, name);
    }

    public SystemaSweepService sweeps() {
        return sweeps;
    }

    /** Remembers a branch's last sweep and the baseline it is judged by; both must be completed snapshots. */
    public SystemaBranch recordSweep(UUID accountId, UUID projectId, String name, UUID sweepId, String baseRef,
            UUID baseSnapshotId) {
        return recordSweep(accountId, projectId, name, sweepId, baseRef, baseSnapshotId, List.of(), null);
    }

    /** As above, plus the advisory gate (card://JAVA-1604) judged on the modules the sweep names as changed. */
    public SystemaBranch recordSweep(UUID accountId, UUID projectId, String name, UUID sweepId, String baseRef,
            UUID baseSnapshotId, List<String> changedModules, SystemaGate.Thresholds thresholds) {
        return recordSweep(accountId, projectId, name, sweepId, baseRef, baseSnapshotId, changedModules, thresholds,
                null);
    }

    /** A supervisor verdict is bound to the request that launched it. */
    public SystemaBranch recordSweep(UUID accountId, UUID projectId, String name, UUID sweepId, String baseRef,
            UUID baseSnapshotId, List<String> changedModules, SystemaGate.Thresholds thresholds, UUID requestId) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        require(baseRef, "baseRef");
        getBranch(accountId, projectId, name);
        verdicts.completed(projectId, sweepId);
        verdicts.completed(projectId, baseSnapshotId);
        var verdict = verdicts.verdict(baseRef, baseSnapshotId, sweepId, changedModules, thresholds);
        if (requestId != null) {
            sweeps.recordVerdict(projectId, name, requestId, verdict);
        } else {
            repository.recordSweep(projectId, name, sweepId, baseRef, baseSnapshotId);
            repository.recordGate(projectId, name, verdict.gateJson(), verdict.changedModulesJson());
            if (sweeps != null) {
                sweeps.complete(projectId, name, sweepId);
            }
        }
        return getBranch(accountId, projectId, name);
    }

    // ---- verdicts ----

    /** Advisory: it gates nothing. A viewer's comparison carries no security findings. */
    public SystemaComparison.Result compare(UUID accountId, UUID projectId, UUID baselineId, UUID sweepId) {
        var access = guard.requireAccess(projectId, accountId);
        return verdicts.compare(projectId, baselineId, sweepId, hide(access.role()));
    }

    /** The verdict of every branch that has been swept. */
    public List<SystemaVerdicts.BranchVerdict> branchVerdicts(UUID accountId, UUID projectId) {
        var access = guard.requireAccess(projectId, accountId);
        return verdicts.verdicts(projectId, hide(access.role()));
    }

    /** Merged branches with their last sweep's domain scores, newest merge first (default 20). */
    public List<SystemaVerdicts.HistoryEntry> history(UUID accountId, UUID projectId, Integer limit) {
        guard.requireAccess(projectId, accountId);
        return verdicts.history(projectId, limit == null ? DEFAULT_SNAPSHOTS : Math.min(limit, 200));
    }

    private static java.util.function.Predicate<String> hide(Role role) {
        return domain -> SECURITY.equals(domain) && role == Role.VIEWER;
    }

    // ---- snapshots ----

    /** Idempotent on (project, tree) among running and completed snapshots; a lost race returns the winner. */
    public Started startSnapshot(UUID accountId, UUID projectId, String ref, String tree, String machine) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        require(ref, "ref");
        require(tree, "tree");
        var live = repository.findLiveByTree(projectId, tree);
        if (live.isPresent()) {
            return new Started(live.get(), true);
        }
        SystemaSnapshot fresh = new SystemaSnapshot(UUID.randomUUID(), projectId, ref, tree,
                SystemaSnapshot.Status.RUNNING, SystemaScore.FORMULA_VERSION, SystemaScore.FORMULA_VERSION, machine,
                0, 0, null, Instant.now(clock), null);
        if (repository.insertSnapshot(fresh)) {
            return new Started(fresh, false);
        }
        return new Started(repository.findLiveByTree(projectId, tree).orElseThrow(
                () -> OfficiumException.conflict("snapshot_race", "The snapshot of this tree changed: try again")),
                true);
    }

    /** Recomputes every score from the sub-metrics; refuses a client total and any write to a finished snapshot. */
    public SnapshotView submit(UUID accountId, UUID projectId, UUID snapshotId, List<DomainSubmission> domains,
            List<ArtifactSubmission> artifacts) {
        var access = guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        SystemaSnapshot snapshot = running(projectId, snapshotId);
        List<DomainSubmission> ds = domains == null ? List.of() : domains;
        List<ArtifactSubmission> as = artifacts == null ? List.of() : artifacts;
        if (as.size() > MAX_ARTIFACTS) {
            throw OfficiumException.badRequest("too_many_artifacts", "A snapshot carries at most " + MAX_ARTIFACTS);
        }
        List<SystemaDomainResult> results = ds.stream().map(d -> result(snapshot.id(), d)).toList();
        long bytes = 0;
        for (ArtifactSubmission a : as) {
            require(a.kind(), "artifact kind");
            int size = a.content() == null ? 0 : a.content().getBytes(StandardCharsets.UTF_8).length;
            if (size > MAX_ARTIFACT_BYTES) {
                throw OfficiumException.badRequest("artifact_too_large",
                        "Artifact " + a.kind() + " is over " + MAX_ARTIFACT_BYTES + " bytes");
            }
            if (SystemaCoverageReport.KIND.equals(a.kind())) {
                SystemaCoverageReport.validate(mapper, a.content());
            }
            bytes += size;
        }
        quota.requireRoom(access.project(), bytes);
        results.forEach(repository::upsertDomainResult);
        as.forEach(a -> repository.upsertArtifact(new SystemaArtifact(UUID.randomUUID(), snapshot.id(), a.kind(),
                a.content() == null ? 0 : a.content().getBytes(StandardCharsets.UTF_8).length, a.content())));
        return view(access.role(), snapshot);
    }

    public SystemaSnapshot complete(UUID accountId, UUID projectId, UUID snapshotId, long tokens, int minutes) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        running(projectId, snapshotId);
        finish(projectId, snapshotId, SystemaSnapshot.Status.COMPLETED, null, tokens, minutes);
        return repository.findSnapshot(projectId, snapshotId).orElseThrow();
    }

    public SystemaSnapshot fail(UUID accountId, UUID projectId, UUID snapshotId, String reason) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        running(projectId, snapshotId);
        finish(projectId, snapshotId, SystemaSnapshot.Status.FAILED, reason == null ? "unspecified" : reason, 0, 0);
        return repository.findSnapshot(projectId, snapshotId).orElseThrow();
    }

    public SnapshotView getSnapshot(UUID accountId, UUID projectId, UUID snapshotId) {
        var access = guard.requireAccess(projectId, accountId);
        return view(access.role(), find(projectId, snapshotId));
    }

    public List<SystemaSnapshot> listSnapshots(UUID accountId, UUID projectId, Integer limit) {
        guard.requireAccess(projectId, accountId);
        return repository.listSnapshots(projectId, limit == null ? DEFAULT_SNAPSHOTS : Math.min(limit, 200));
    }

    /** The latest completed snapshot of a tree, or null when none: callers read null as "not measured". */
    public SnapshotView findByTree(UUID accountId, UUID projectId, String tree) {
        var access = guard.requireAccess(projectId, accountId);
        return repository.findLatestCompletedByTree(projectId, tree).map(s -> view(access.role(), s)).orElse(null);
    }

    // ---- internals ----

    private SystemaDomainResult result(UUID snapshotId, DomainSubmission d) {
        if (d.total() != null) {
            throw OfficiumException.badRequest("total_not_accepted",
                    "Officium computes a domain's score from its sub-metrics: send no total (" + d.domain() + ")");
        }
        List<SubMetric> sub = d.subMetrics() == null ? List.of() : d.subMetrics();
        List<Modifier> mods = d.modifiers() == null ? List.of() : d.modifiers();
        OptionalInt score;
        try {
            mods = SystemaScore.resolve(d.domain(), mods);
            score = SystemaScore.compute(d.domain(), sub, mods);
        } catch (IllegalArgumentException e) {
            throw OfficiumException.badRequest("invalid_submission", e.getMessage());
        }
        return new SystemaDomainResult(snapshotId, d.domain(), score.isPresent() ? score.getAsInt() : null,
                json(sub), json(mods), json(d.highlights() == null ? List.of() : d.highlights()),
                json(d.insights() == null ? List.of() : d.insights()),
                json(d.findings() == null ? List.<Finding>of() : d.findings()));
    }

    private SnapshotView view(Role role, SystemaSnapshot snapshot) {
        List<SystemaDomainResult> results = repository.domainResults(snapshot.id()).stream()
                .map(r -> SECURITY.equals(r.domain()) && role == Role.VIEWER ? redacted(r) : r)
                .toList();
        return new SnapshotView(snapshot, results, repository.artifacts(snapshot.id()));
    }

    /** A security result keeps its score; its highlights and insights are for editors only. */
    private static SystemaDomainResult redacted(SystemaDomainResult r) {
        return new SystemaDomainResult(r.snapshotId(), r.domain(), r.score(), r.subMetricsJson(), r.modifiersJson(),
                "[]", "[]", "[]");
    }

    private SystemaSnapshot find(UUID projectId, UUID id) {
        return repository.findSnapshot(projectId, id).orElseThrow(
                () -> OfficiumException.notFound("snapshot_not_found", "No Systema snapshot " + id));
    }

    private SystemaSnapshot running(UUID projectId, UUID id) {
        SystemaSnapshot s = find(projectId, id);
        if (s.status() != SystemaSnapshot.Status.RUNNING) {
            throw OfficiumException.conflict("snapshot_finished", "Snapshot " + id + " is already " + s.status());
        }
        return s;
    }

    private void finish(UUID projectId, UUID id, SystemaSnapshot.Status to, String reason, long tokens, int minutes) {
        if (!repository.finishSnapshot(projectId, id, to, reason, tokens, minutes, Instant.now(clock))) {
            throw OfficiumException.conflict("snapshot_finished", "Snapshot " + id + " is no longer running");
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw OfficiumException.badRequest("invalid_submission", "Not serializable: " + e.getOriginalMessage());
        }
    }

    private static void require(String value, String what) {
        if (value == null || value.isBlank()) {
            throw OfficiumException.badRequest("missing_field", what + " is required");
        }
    }
}
