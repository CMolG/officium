package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.SystemaService;
import com.javadaba.contexts.officium.application.SystemaService.ArtifactSubmission;
import com.javadaba.contexts.officium.application.SystemaService.DomainSubmission;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.SystemaComparison.Finding;
import com.javadaba.contexts.officium.domain.SystemaScore.Modifier;
import com.javadaba.contexts.officium.domain.SystemaScore.SubMetric;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Systema's control branches and snapshots (card://JAVA-1601, contract {@code contracts/systema}). Officium recomputes
 * every score from the submitted sub-metrics: a total is refused.
 */
final class McpSystema {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";
    private static final String EX_SNAPSHOT = "22222222-2222-2222-2222-222222222222";
    private static final String READ_SCOPE = "officium:read";
    private static final String WRITE_SCOPE = "officium:write";

    private McpSystema() {
    }

    static List<McpOperation<OfficiumCaller>> operations(SystemaService systema) {
        return List.of(
                branch("systema.branches.open", "Records a control branch with its base ref and base tree. "
                        + "Idempotent on (project, name): a second open returns the branch already there.",
                        Map.of("name", McpSchemas.string(), "baseRef", McpSchemas.string(), "baseTree",
                                McpSchemas.string()),
                        List.of("projectId", "name", "baseRef", "baseTree"), McpOperation.WRITE, WRITE_SCOPE,
                        (c, p) -> systema.openBranch(c.accountId(), id(p), name(p), str(p, "baseRef"),
                                str(p, "baseTree"))),
                branch("systema.branches.list", "The project's Systema control branches, open and merged.", Map.of(),
                        List.of("projectId"), McpOperation.READ, READ_SCOPE,
                        (c, p) -> systema.listBranches(c.accountId(), id(p))),
                branch("systema.branches.get", "One control branch by name.", Map.of("name", McpSchemas.string()),
                        List.of("projectId", "name"), McpOperation.READ, READ_SCOPE,
                        (c, p) -> systema.getBranch(c.accountId(), id(p), name(p))),
                branch("systema.branches.close", "Closes a branch as `merged` or `abandoned`.",
                        Map.of("name", McpSchemas.string(), "status", McpSchemas.stringEnum("merged", "abandoned"),
                                "mergeCommit", McpSchemas.string(), "mergeTree", McpSchemas.string()),
                        List.of("projectId", "name", "status"), McpOperation.WRITE, WRITE_SCOPE,
                        (c, p) -> systema.closeBranch(c.accountId(), id(p), name(p), str(p, "status"),
                                McpParams.string(p, "mergeCommit", null), McpParams.string(p, "mergeTree", null))),
                branch("systema.branches.recordSweep", "Remembers a branch's last sweep snapshot and the baseline "
                        + "(ref and snapshot) it is judged by, and the advisory coverage gate over the changed modules. "
                        + "Both snapshots must be completed. With requestId, it only completes that request.",
                        Map.of("name", McpSchemas.string(), "sweepId", McpSchemas.string(), "baseRef",
                                McpSchemas.string(), "baseSnapshotId", McpSchemas.string(), "changedModules",
                                McpSchemas.array(McpSchemas.string()),
                                "coverageDropPoints", McpSchemas.number(),
                                "mutationScore", McpSchemas.number(),
                                "noNewDuplicatedBlock", McpSchemas.bool(),
                                "noNewComplexFunction", McpSchemas.bool(), "requestId", McpSchemas.string()),
                        List.of("projectId", "name", "sweepId", "baseRef", "baseSnapshotId"), McpOperation.WRITE,
                        WRITE_SCOPE, (c, p) -> systema.recordSweep(c.accountId(), id(p), name(p),
                                McpParams.uuid(p, "sweepId"), str(p, "baseRef"), McpParams.uuid(p, "baseSnapshotId"),
                                McpParams.stringArray(p, "changedModules"), drop(p),
                                McpParams.optionalUuid(p, "requestId"))),
                branch("systema.branches.verdicts", "The verdict of every swept branch: regressed, improved, "
                        + "unchanged or not-measured per domain and sub-metric, with new and resolved findings. "
                        + "Advisory: it gates nothing.", Map.of(), List.of("projectId"), McpOperation.READ, READ_SCOPE,
                        (c, p) -> systema.branchVerdicts(c.accountId(), id(p))),
                snapshot("systema.compare", "Compares a sweep snapshot with a baseline snapshot (both completed). "
                        + "Not measured on either side is never a regression.",
                        Map.of("baselineId", McpSchemas.string(), "sweepId", McpSchemas.string()),
                        List.of("projectId", "baselineId", "sweepId"), McpOperation.READ, READ_SCOPE,
                        (c, p) -> systema.compare(c.accountId(), id(p), McpParams.uuid(p, "baselineId"),
                                McpParams.uuid(p, "sweepId"))),
                branch("systema.history", "Merged branches with each domain's score on their last sweep, newest "
                        + "merge first (default 20).", Map.of("limit", McpSchemas.integer()), List.of("projectId"),
                        McpOperation.READ, READ_SCOPE,
                        (c, p) -> systema.history(c.accountId(), id(p), McpParams.integer(p, "limit", null))),
                snapshot("systema.snapshots.start", "Starts the snapshot of a commit's tree. Idempotent on the tree: "
                        + "a running or completed snapshot of it is returned with `reused: true` and nothing new runs.",
                        Map.of("ref", McpSchemas.string(), "tree", McpSchemas.string(), "machine",
                                McpSchemas.string()),
                        List.of("projectId", "ref", "tree"), McpOperation.WRITE, WRITE_SCOPE,
                        (c, p) -> systema.startSnapshot(c.accountId(), id(p), str(p, "ref"), str(p, "tree"),
                                McpParams.string(p, "machine", null))),
                snapshot("systema.snapshots.submit", "Submits a running snapshot's domain results as sub-metrics "
                        + "(`value` 0..100, null = not measured) and modifiers; Officium computes each score. Sending "
                        + "a `total` is refused. `artifacts` are size-capped (1 MiB each, 8 per snapshot) and count "
                        + "against the owner's storage.",
                        Map.of("snapshotId", McpSchemas.string(), "domains", McpSchemas.array(McpSchemas.object()),
                                "artifacts", McpSchemas.array(McpSchemas.object())),
                        List.of("projectId", "snapshotId"), McpOperation.WRITE, WRITE_SCOPE,
                        (c, p) -> systema.submit(c.accountId(), id(p), snapshotId(p), domains(p.path("domains")),
                                artifacts(p.path("artifacts")))),
                snapshot("systema.snapshots.complete", "Finishes a running snapshot as completed. One-way.",
                        Map.of("snapshotId", McpSchemas.string(), "tokens", McpSchemas.integer(), "minutes",
                                McpSchemas.integer()),
                        List.of("projectId", "snapshotId"), McpOperation.WRITE, WRITE_SCOPE,
                        (c, p) -> systema.complete(c.accountId(), id(p), snapshotId(p),
                                McpParams.integer(p, "tokens", 0), McpParams.integer(p, "minutes", 0))),
                snapshot("systema.snapshots.fail", "Finishes a running snapshot as failed, with the reason. One-way; "
                        + "the tree can then be started again.",
                        Map.of("snapshotId", McpSchemas.string(), "reason", McpSchemas.string()),
                        List.of("projectId", "snapshotId"), McpOperation.WRITE, WRITE_SCOPE,
                        (c, p) -> systema.fail(c.accountId(), id(p), snapshotId(p),
                                McpParams.string(p, "reason", null))),
                snapshot("systema.snapshots.get", "A snapshot with its domain results (`score` null = not measured) "
                        + "and artifacts. A viewer does not see the security domain's highlights and insights.",
                        Map.of("snapshotId", McpSchemas.string()), List.of("projectId", "snapshotId"),
                        McpOperation.READ, READ_SCOPE,
                        (c, p) -> systema.getSnapshot(c.accountId(), id(p), snapshotId(p))),
                snapshot("systema.snapshots.list", "The project's snapshots, newest first (default 20).",
                        Map.of("limit", McpSchemas.integer()), List.of("projectId"), McpOperation.READ, READ_SCOPE,
                        (c, p) -> systema.listSnapshots(c.accountId(), id(p), McpParams.integer(p, "limit", null))),
                snapshot("systema.snapshots.findByTree", "The latest COMPLETED snapshot of a tree, or `null` when "
                        + "none: read null as \"not measured\", never as a number.",
                        Map.of("tree", McpSchemas.string()), List.of("projectId", "tree"), McpOperation.READ,
                        READ_SCOPE, (c, p) -> {
                            var found = systema.findByTree(c.accountId(), id(p), str(p, "tree"));
                            return found == null ? Map.of("snapshot", "none") : found;
                        }));
    }

    private static McpOperation<OfficiumCaller> branch(String key, String summary, Map<String, Object> extra,
            List<String> required, String mode, String scope, McpOperation.Handler<OfficiumCaller> handler) {
        return operation(key, summary, extra, required, mode, scope, handler, Map.of("name", "control/sprint-1"));
    }

    private static McpOperation<OfficiumCaller> snapshot(String key, String summary, Map<String, Object> extra,
            List<String> required, String mode, String scope, McpOperation.Handler<OfficiumCaller> handler) {
        return operation(key, summary, extra, required, mode, scope, handler, Map.of("snapshotId", EX_SNAPSHOT));
    }

    private static McpOperation<OfficiumCaller> operation(String key, String summary, Map<String, Object> extra,
            List<String> required, String mode, String scope, McpOperation.Handler<OfficiumCaller> handler,
            Map<String, Object> example) {
        Map<String, Object> properties = new java.util.LinkedHashMap<>(Map.of("projectId", McpSchemas.string()));
        properties.putAll(extra);
        Map<String, Object> ex = new java.util.LinkedHashMap<>(Map.of("projectId", EX_PROJECT));
        ex.putAll(example);
        return new McpOperation<>(key, summary, mode, scope, McpSchemas.schema(properties, required), ex, handler);
    }

    private static UUID id(JsonNode p) {
        return McpParams.uuid(p, "projectId");
    }

    private static UUID snapshotId(JsonNode p) {
        return McpParams.uuid(p, "snapshotId");
    }

    private static String name(JsonNode p) {
        return McpParams.requiredString(p, "name");
    }

    private static String str(JsonNode p, String field) {
        return McpParams.requiredString(p, field);
    }

    private static List<DomainSubmission> domains(JsonNode node) {
        List<DomainSubmission> out = new ArrayList<>();
        node.forEach(d -> out.add(new DomainSubmission(d.path("domain").asText(null), subMetrics(d.path("subMetrics")),
                modifiers(d.path("modifiers")), texts(d.path("highlights")), texts(d.path("insights")),
                d.has("total") ? d.get("total").asText() : null, findings(d.path("findings")))));
        return out;
    }

    private static List<SubMetric> subMetrics(JsonNode node) {
        List<SubMetric> out = new ArrayList<>();
        node.forEach(m -> out.add(new SubMetric(m.path("id").asText(null),
                m.hasNonNull("value") ? m.get("value").asDouble() : null,
                m.hasNonNull("source") ? m.get("source").asText() : null,
                m.hasNonNull("evidence") ? m.get("evidence").asText() : null)));
        return out;
    }

    private static List<Finding> findings(JsonNode node) {
        List<Finding> out = new ArrayList<>();
        node.forEach(f -> out.add(new Finding(f.path("id").asText(null), f.path("title").asText(null),
                f.hasNonNull("path") ? f.get("path").asText() : null, f.path("evidence").asText(null))));
        return out;
    }

    private static List<Modifier> modifiers(JsonNode node) {
        List<Modifier> out = new ArrayList<>();
        node.forEach(m -> out
                .add(new Modifier(m.path("id").asText(null), m.path(m.has("count") ? "count" : "flat").asDouble(0),
                        m.path("multiplier").asDouble(1))));
        return out;
    }

    /** A highlight or insight: a plain text, or an object {id, title, path, evidence} kept as sent. */
    private static List<Object> texts(JsonNode node) {
        List<Object> out = new ArrayList<>();
        node.forEach(t -> out.add(t.isTextual() ? t.asText() : t));
        return out;
    }

    private static List<ArtifactSubmission> artifacts(JsonNode node) {
        List<ArtifactSubmission> out = new ArrayList<>();
        node.forEach(a -> out.add(new ArtifactSubmission(a.path("kind").asText(null),
                a.hasNonNull("content") ? a.get("content").asText() : null)));
        return out;
    }

    private static com.javadaba.contexts.officium.domain.SystemaGate.Thresholds drop(
            com.fasterxml.jackson.databind.JsonNode p) {
        return com.javadaba.contexts.officium.domain.SystemaGate.Thresholds.of(
                McpParams.number(p, "coverageDropPoints", null), McpParams.number(p, "mutationScore", null),
                p.hasNonNull("noNewDuplicatedBlock") ? p.get("noNewDuplicatedBlock").asBoolean() : null,
                p.hasNonNull("noNewComplexFunction") ? p.get("noNewComplexFunction").asBoolean() : null);
    }
}
