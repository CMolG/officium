package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.SystemaArtifact;
import com.javadaba.contexts.officium.domain.SystemaBranch;
import com.javadaba.contexts.officium.domain.SystemaDomainResult;
import com.javadaba.contexts.officium.domain.SystemaSnapshot;
import com.javadaba.contexts.officium.domain.ports.SystemaRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JdbcSystemaRepository implements SystemaRepository {

    private static final String BRANCH = "select id, project_id, name, base_ref, base_tree, status, opened_at, closed_at, "
            + "last_sweep_id, sweep_base_ref, sweep_base_snapshot_id, merge_commit, merge_tree, gate, changed_modules "
            + "from officium_systema_branch";
    private static final String SNAPSHOT = "select id, project_id, ref, tree, status, formula_version, rubric_version, "
            + "machine, tokens, minutes, failure_reason, started_at, finished_at from officium_systema_snapshot";

    private final DataSource dataSource;

    public JdbcSystemaRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean insertBranch(SystemaBranch b) {
        return insertOrConflict(
                "insert into officium_systema_branch (id, project_id, name, base_ref, base_tree, status, "
                        + "opened_at, closed_at) values (?, ?, ?, ?, ?, ?, ?, ?)",
                s -> {
                    s.setObject(1, b.id());
                    s.setObject(2, b.projectId());
                    s.setString(3, b.name());
                    s.setString(4, b.baseRef());
                    s.setString(5, b.baseTree());
                    s.setString(6, db(b.status()));
                    s.setTimestamp(7, Timestamp.from(b.openedAt()));
                    s.setTimestamp(8, b.closedAt() == null ? null : Timestamp.from(b.closedAt()));
                });
    }

    @Override
    public Optional<SystemaBranch> findBranch(UUID projectId, String name) {
        return one(BRANCH + " where project_id = ? and name = ?", s -> {
            s.setObject(1, projectId);
            s.setString(2, name);
        }, JdbcSystemaRepository::branch);
    }

    @Override
    public List<SystemaBranch> listBranches(UUID projectId) {
        return many(BRANCH + " where project_id = ? order by opened_at desc", s -> s.setObject(1, projectId),
                JdbcSystemaRepository::branch);
    }

    @Override
    public void closeBranch(UUID projectId, String name, SystemaBranch.Status status, Instant at) {
        update("update officium_systema_branch set status = ?, closed_at = ? where project_id = ? and name = ?", s -> {
            s.setString(1, db(status));
            s.setTimestamp(2, Timestamp.from(at));
            s.setObject(3, projectId);
            s.setString(4, name);
        });
    }

    @Override
    public void closeMerged(UUID projectId, String name, Instant at, String mergeCommit, String mergeTree) {
        update("update officium_systema_branch set status = 'merged', closed_at = ?, merge_commit = ?, merge_tree = ? "
                + "where project_id = ? and name = ?", s -> {
                    s.setTimestamp(1, Timestamp.from(at));
                    s.setString(2, mergeCommit);
                    s.setString(3, mergeTree);
                    s.setObject(4, projectId);
                    s.setString(5, name);
                });
    }

    @Override
    public void recordSweep(UUID projectId, String name, UUID sweepId, String sweepBaseRef, UUID sweepBaseSnapshotId) {
        update("update officium_systema_branch set last_sweep_id = ?, sweep_base_ref = ?, sweep_base_snapshot_id = ? "
                + "where project_id = ? and name = ?", s -> {
                    s.setObject(1, sweepId);
                    s.setString(2, sweepBaseRef);
                    s.setObject(3, sweepBaseSnapshotId);
                    s.setObject(4, projectId);
                    s.setString(5, name);
                });
    }

    @Override
    public void recordGate(UUID projectId, String name, String gateJson, String changedModulesJson) {
        update("update officium_systema_branch set gate = ?, changed_modules = ? where project_id = ? and name = ?",
                s -> {
                    s.setString(1, gateJson);
                    s.setString(2, changedModulesJson);
                    s.setObject(3, projectId);
                    s.setString(4, name);
                });
    }

    @Override
    public boolean insertSnapshot(SystemaSnapshot n) {
        return insertOrConflict(
                "insert into officium_systema_snapshot (id, project_id, ref, tree, status, formula_version, "
                        + "rubric_version, machine, tokens, minutes, failure_reason, started_at, finished_at) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                s -> {
                    s.setObject(1, n.id());
                    s.setObject(2, n.projectId());
                    s.setString(3, n.ref());
                    s.setString(4, n.tree());
                    s.setString(5, db(n.status()));
                    s.setString(6, n.formulaVersion());
                    s.setString(7, n.rubricVersion());
                    s.setString(8, n.machine());
                    s.setLong(9, n.tokens());
                    s.setInt(10, n.minutes());
                    s.setString(11, n.failureReason());
                    s.setTimestamp(12, Timestamp.from(n.startedAt()));
                    s.setTimestamp(13, n.finishedAt() == null ? null : Timestamp.from(n.finishedAt()));
                });
    }

    @Override
    public Optional<SystemaSnapshot> findSnapshot(UUID projectId, UUID id) {
        return one(SNAPSHOT + " where project_id = ? and id = ?", s -> {
            s.setObject(1, projectId);
            s.setObject(2, id);
        }, JdbcSystemaRepository::snapshot);
    }

    @Override
    public Optional<SystemaSnapshot> findLiveByTree(UUID projectId, String tree) {
        return one(SNAPSHOT + " where project_id = ? and tree = ? and status <> 'failed'", s -> {
            s.setObject(1, projectId);
            s.setString(2, tree);
        }, JdbcSystemaRepository::snapshot);
    }

    @Override
    public Optional<SystemaSnapshot> findLatestCompletedByTree(UUID projectId, String tree) {
        return one(SNAPSHOT + " where project_id = ? and tree = ? and status = 'completed' "
                + "order by finished_at desc limit 1", s -> {
                    s.setObject(1, projectId);
                    s.setString(2, tree);
                }, JdbcSystemaRepository::snapshot);
    }

    @Override
    public List<SystemaSnapshot> listSnapshots(UUID projectId, int limit) {
        return many(SNAPSHOT + " where project_id = ? order by started_at desc limit ?", s -> {
            s.setObject(1, projectId);
            s.setInt(2, limit);
        }, JdbcSystemaRepository::snapshot);
    }

    @Override
    public boolean finishSnapshot(UUID projectId, UUID id, SystemaSnapshot.Status status, String failureReason,
            long tokens, int minutes, Instant at) {
        return update("update officium_systema_snapshot set status = ?, failure_reason = ?, tokens = ?, minutes = ?, "
                + "finished_at = ? where project_id = ? and id = ? and status = 'running'", s -> {
                    s.setString(1, db(status));
                    s.setString(2, failureReason);
                    s.setLong(3, tokens);
                    s.setInt(4, minutes);
                    s.setTimestamp(5, Timestamp.from(at));
                    s.setObject(6, projectId);
                    s.setObject(7, id);
                }) > 0;
    }

    @Override
    public void upsertDomainResult(SystemaDomainResult r) {
        update("insert into officium_systema_domain_result (snapshot_id, domain, score, sub_metrics, modifiers, highlights, "
                + "insights, findings) values (?, ?, ?, cast(? as jsonb), cast(? as jsonb), cast(? as jsonb), "
                + "cast(? as jsonb), cast(? as jsonb)) "
                + "on conflict (snapshot_id, domain) do update set score = excluded.score, sub_metrics = excluded.sub_metrics, "
                + "modifiers = excluded.modifiers, highlights = excluded.highlights, insights = excluded.insights, "
                + "findings = excluded.findings",
                s -> {
                    s.setObject(1, r.snapshotId());
                    s.setString(2, r.domain());
                    s.setObject(3, r.score(), java.sql.Types.INTEGER);
                    s.setString(4, r.subMetricsJson());
                    s.setString(5, r.modifiersJson());
                    s.setString(6, r.highlightsJson());
                    s.setString(7, r.insightsJson());
                    s.setString(8, r.findingsJson());
                });
    }

    @Override
    public List<SystemaDomainResult> domainResults(UUID snapshotId) {
        return many("select snapshot_id, domain, score, sub_metrics::text, modifiers::text, highlights::text, "
                + "insights::text, findings::text from officium_systema_domain_result where snapshot_id = ? order by domain",
                s -> s.setObject(1, snapshotId),
                rs -> new SystemaDomainResult(rs.getObject(1, UUID.class), rs.getString(2),
                        (Integer) rs.getObject(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7),
                        rs.getString(8)));
    }

    @Override
    public void upsertArtifact(SystemaArtifact a) {
        update("insert into officium_systema_artifact (id, snapshot_id, kind, bytes, content) values (?, ?, ?, ?, ?) "
                + "on conflict (snapshot_id, kind) do update set bytes = excluded.bytes, content = excluded.content",
                s -> {
                    s.setObject(1, a.id());
                    s.setObject(2, a.snapshotId());
                    s.setString(3, a.kind());
                    s.setInt(4, a.bytes());
                    s.setString(5, a.content());
                });
    }

    @Override
    public List<SystemaArtifact> artifacts(UUID snapshotId) {
        return many("select id, snapshot_id, kind, bytes, content from officium_systema_artifact where snapshot_id = ? "
                + "order by kind", s -> s.setObject(1, snapshotId),
                rs -> new SystemaArtifact(rs.getObject(1, UUID.class),
                        rs.getObject(2, UUID.class), rs.getString(3), rs.getInt(4), rs.getString(5)));
    }

    // --- plumbing -----------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    @FunctionalInterface
    private interface Mapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private static String db(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static SystemaBranch branch(ResultSet rs) throws SQLException {
        Timestamp closed = rs.getTimestamp(8);
        return new SystemaBranch(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                rs.getString(4), rs.getString(5),
                SystemaBranch.Status.valueOf(rs.getString(6).toUpperCase(Locale.ROOT)),
                rs.getTimestamp(7).toInstant(), closed == null ? null : closed.toInstant(),
                rs.getObject(9, UUID.class), rs.getString(10), rs.getObject(11, UUID.class), rs.getString(12),
                rs.getString(13), rs.getString(14), rs.getString(15));
    }

    private static SystemaSnapshot snapshot(ResultSet rs) throws SQLException {
        Timestamp finished = rs.getTimestamp(13);
        return new SystemaSnapshot(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                rs.getString(4), SystemaSnapshot.Status.valueOf(rs.getString(5).toUpperCase(Locale.ROOT)),
                rs.getString(6), rs.getString(7), rs.getString(8), rs.getLong(9), rs.getInt(10), rs.getString(11),
                rs.getTimestamp(12).toInstant(), finished == null ? null : finished.toInstant());
    }

    private boolean insertOrConflict(String sql, Binder binder) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            statement.executeUpdate();
            return true;
        } catch (SQLException ex) {
            if ("23505".equals(ex.getSQLState())) {
                return false;
            }
            throw new IllegalStateException("Unable to write Systema data", ex);
        }
    }

    private int update(String sql, Binder binder) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            return statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to write Systema data", ex);
        }
    }

    private <T> Optional<T> one(String sql, Binder binder, Mapper<T> mapper) {
        List<T> rows = many(sql, binder, mapper);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    private <T> List<T> many(String sql, Binder binder, Mapper<T> mapper) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            List<T> rows = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapper.map(rs));
                }
            }
            return rows;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read Systema data", ex);
        }
    }
}
