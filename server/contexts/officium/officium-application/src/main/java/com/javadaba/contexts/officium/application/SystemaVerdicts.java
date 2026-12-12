package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.SystemaBranch;
import com.javadaba.contexts.officium.domain.SystemaComparison;
import com.javadaba.contexts.officium.domain.SystemaComparison.Finding;
import com.javadaba.contexts.officium.domain.SystemaComparison.Side;
import com.javadaba.contexts.officium.domain.SystemaDomainResult;
import com.javadaba.contexts.officium.domain.SystemaGate;
import com.javadaba.contexts.officium.domain.SystemaScore.SubMetric;
import com.javadaba.contexts.officium.domain.SystemaSnapshot;
import com.javadaba.contexts.officium.domain.ports.SystemaRepository;
import com.javadaba.contexts.officium.domain.ports.SystemaSweepRequests.Verdict;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Reads of Systema's sweeps (card://JAVA-1602): the verdict between two snapshots, each branch's verdict and the
 * merged history. Computed on read from the stored results, so every client sees one verdict.
 */
public final class SystemaVerdicts {

    private static final TypeReference<List<SubMetric>> SUB_METRICS = new TypeReference<>() {
    };
    private static final TypeReference<List<Finding>> FINDINGS = new TypeReference<>() {
    };

    private final SystemaRepository repository;
    private final ObjectMapper mapper;

    SystemaVerdicts(SystemaRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    /** A branch's last sweep against the baseline it was judged by; {@code baseMoved} when that is not the opening base. */
    public record BranchVerdict(String name, UUID sweepId, UUID baselineId, String sweepBaseRef, String openedBaseRef,
            boolean baseMoved, SystemaComparison.Result verdict, SystemaGate.Result gate, List<String> changedModules) {
    }

    /** A merged branch with the score of each domain on its last sweep (null = not measured). */
    public record HistoryEntry(String name, String mergeCommit, Instant mergedAt, UUID sweepId,
            Map<String, Integer> scores) {
    }

    /** {@code hideFindings} drops the findings of domains the caller may not read (security, for a viewer). */
    SystemaComparison.Result compare(UUID projectId, UUID baselineId, UUID sweepId, Predicate<String> hideFindings) {
        List<Side> before = sides(completed(projectId, baselineId), hideFindings);
        List<Side> after = sides(completed(projectId, sweepId), hideFindings);
        try {
            return SystemaComparison.compare(before, after);
        } catch (IllegalArgumentException e) {
            throw OfficiumException.badRequest("invalid_comparison", e.getMessage());
        }
    }

    List<BranchVerdict> verdicts(UUID projectId, Predicate<String> hideFindings) {
        return repository.listBranches(projectId).stream()
                .filter(b -> b.lastSweepId() != null && b.sweepBaseSnapshotId() != null)
                .map(b -> new BranchVerdict(b.name(), b.lastSweepId(), b.sweepBaseSnapshotId(), b.sweepBaseRef(),
                        b.baseRef(), b.sweepBaseRef() != null && !b.sweepBaseRef().equals(b.baseRef()),
                        compare(projectId, b.sweepBaseSnapshotId(), b.lastSweepId(), hideFindings),
                        SystemaGates.read(mapper, b.gateJson()),
                        SystemaGates.readModules(mapper, b.changedModulesJson())))
                .toList();
    }

    /** Merged branches that were swept, newest merge first. */
    List<HistoryEntry> history(UUID projectId, int limit) {
        return repository.listBranches(projectId).stream()
                .filter(b -> b.status() == SystemaBranch.Status.MERGED && b.lastSweepId() != null
                        && b.closedAt() != null)
                .sorted(Comparator.comparing(SystemaBranch::closedAt).reversed())
                .limit(limit)
                .map(b -> new HistoryEntry(b.name(), b.mergeCommit(), b.closedAt(), b.lastSweepId(),
                        scores(b.lastSweepId())))
                .toList();
    }

    /** Judges the sweep against its baseline on the coverage reports they carry. */
    Verdict verdict(String baseRef, UUID baselineId, UUID sweepId, List<String> changed,
            SystemaGate.Thresholds thresholds) {
        SystemaGate.Result result = SystemaGate.evaluate(coverageReport(baselineId), coverageReport(sweepId),
                new java.util.HashSet<>(changed == null ? List.of() : changed),
                thresholds == null ? SystemaGate.Thresholds.DEFAULTS : thresholds);
        return new Verdict(sweepId, baseRef, baselineId, SystemaGates.write(mapper, result),
                SystemaGates.writeModules(mapper, changed));
    }

    private SystemaGate.Report coverageReport(UUID snapshotId) {
        return repository.artifacts(snapshotId).stream().filter(a -> SystemaCoverageReport.KIND.equals(a.kind()))
                .findFirst().map(a -> SystemaGates.report(mapper, a.content())).orElse(null);
    }

    SystemaSnapshot completed(UUID projectId, UUID id) {
        SystemaSnapshot s = repository.findSnapshot(projectId, id).orElseThrow(
                () -> OfficiumException.notFound("snapshot_not_found", "No Systema snapshot " + id));
        if (s.status() != SystemaSnapshot.Status.COMPLETED) {
            throw OfficiumException.conflict("snapshot_not_completed", "Snapshot " + id + " is " + s.status());
        }
        return s;
    }

    private Map<String, Integer> scores(UUID snapshotId) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        repository.domainResults(snapshotId).forEach(r -> scores.put(r.domain(), r.score()));
        return scores;
    }

    private List<Side> sides(SystemaSnapshot snapshot, Predicate<String> hideFindings) {
        return repository.domainResults(snapshot.id()).stream().map(r -> side(r, hideFindings.test(r.domain())))
                .toList();
    }

    private Side side(SystemaDomainResult r, boolean hide) {
        return new Side(r.domain(), r.score(), read(r.subMetricsJson(), SUB_METRICS),
                hide ? List.of() : read(r.findingsJson(), FINDINGS));
    }

    private <T> List<T> read(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw OfficiumException.badRequest("invalid_stored_result",
                    "Unreadable stored result: " + e.getOriginalMessage());
        }
    }
}
