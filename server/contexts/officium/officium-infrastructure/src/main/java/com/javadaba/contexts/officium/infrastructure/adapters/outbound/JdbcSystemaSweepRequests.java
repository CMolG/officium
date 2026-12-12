package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.SystemaSweepRequest;
import com.javadaba.contexts.officium.domain.SystemaSweepRequest.RunnerKind;
import com.javadaba.contexts.officium.domain.SystemaSweepRequest.State;
import com.javadaba.contexts.officium.domain.ports.SystemaSweepRequests;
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
public class JdbcSystemaSweepRequests implements SystemaSweepRequests {

    private static final String SELECT = "select id, project_id, branch, state, runner_kind, runner_ref, requested_by, "
            + "requested_at, started_at, finished_at, failure_reason, sweep_id from officium_systema_sweep_request";
    private static final String PENDING = "state in ('queued', 'running')";

    private final DataSource dataSource;

    public JdbcSystemaSweepRequests(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public SystemaSweepRequest enqueue(UUID projectId, String branch, String requestedBy, Instant at) {
        SystemaSweepRequest fresh = SystemaSweepRequest.queued(projectId, branch, requestedBy, at);
        int inserted = update(
                "insert into officium_systema_sweep_request (id, project_id, branch, state, requested_by, "
                        + "requested_at) values (?, ?, ?, 'queued', ?, ?) on conflict do nothing",
                s -> {
                    s.setObject(1, fresh.id());
                    s.setObject(2, projectId);
                    s.setString(3, branch);
                    s.setString(4, requestedBy);
                    s.setTimestamp(5, Timestamp.from(at));
                });
        if (inserted == 1) {
            return fresh;
        }
        return pendingOf(projectId, branch).orElseThrow(() -> new IllegalStateException("Sweep request vanished"));
    }

    @Override
    public Optional<SystemaSweepRequest> find(UUID projectId, UUID id) {
        return many(SELECT + " where project_id = ? and id = ?", s -> {
            s.setObject(1, projectId);
            s.setObject(2, id);
        }).stream().findFirst();
    }

    @Override
    public boolean claim(UUID projectId, UUID id, RunnerKind kind, String runnerRef, Instant at) {
        return update("update officium_systema_sweep_request set state = 'running', runner_kind = ?, runner_ref = ?, "
                + "started_at = ? where project_id = ? and id = ? and state = 'queued'", s -> {
                    s.setString(1, db(kind));
                    s.setString(2, runnerRef);
                    s.setTimestamp(3, Timestamp.from(at));
                    s.setObject(4, projectId);
                    s.setObject(5, id);
                }) == 1;
    }

    @Override
    public Optional<SystemaSweepRequest> complete(UUID projectId, String branch, UUID sweepId, Instant at) {
        Optional<SystemaSweepRequest> pending = pendingOf(projectId, branch);
        if (pending.isEmpty()) {
            return Optional.empty();
        }
        int done = update("update officium_systema_sweep_request set state = 'done', sweep_id = ?, finished_at = ? "
                + "where id = ? and " + PENDING, s -> {
                    s.setObject(1, sweepId);
                    s.setTimestamp(2, Timestamp.from(at));
                    s.setObject(3, pending.get().id());
                });
        return done == 1 ? find(projectId, pending.get().id()) : Optional.empty();
    }

    @Override
    public boolean recordVerdict(UUID projectId, String branch, UUID requestId, Verdict verdict, Instant at) {
        return update(
                """
                        WITH completed AS (
                            UPDATE officium_systema_sweep_request AS r
                            SET state = 'done', sweep_id = ?, finished_at = ?
                            WHERE r.project_id = ? AND r.branch = ? AND r.id = ? AND r.state IN ('queued', 'running')
                              AND EXISTS (SELECT 1 FROM officium_systema_branch b
                                          WHERE b.project_id = r.project_id AND b.name = r.branch FOR UPDATE)
                            RETURNING r.project_id, r.branch, r.sweep_id
                        )
                        UPDATE officium_systema_branch AS b
                        SET last_sweep_id = c.sweep_id, sweep_base_ref = ?, sweep_base_snapshot_id = ?, gate = ?, changed_modules = ?
                        FROM completed c
                        WHERE b.project_id = c.project_id AND b.name = c.branch
                        """,
                s -> {
                    s.setObject(1, verdict.sweepId());
                    s.setTimestamp(2, Timestamp.from(at));
                    s.setObject(3, projectId);
                    s.setString(4, branch);
                    s.setObject(5, requestId);
                    s.setString(6, verdict.baseRef());
                    s.setObject(7, verdict.baseSnapshotId());
                    s.setString(8, verdict.gateJson());
                    s.setString(9, verdict.changedModulesJson());
                }) == 1;
    }

    @Override
    public boolean fail(UUID projectId, UUID id, String reason, Instant at) {
        return update("update officium_systema_sweep_request set state = 'failed', failure_reason = ?, finished_at = ? "
                + "where project_id = ? and id = ? and " + PENDING, s -> {
                    s.setString(1, SystemaSweepRequest.boundedReason(reason));
                    s.setTimestamp(2, Timestamp.from(at));
                    s.setObject(3, projectId);
                    s.setObject(4, id);
                }) == 1;
    }

    @Override
    public int expire(UUID projectId, Instant queuedBefore, Instant runningBefore, Instant at) {
        int queued = update("update officium_systema_sweep_request set state = 'failed', failure_reason = ?, "
                + "finished_at = ? where project_id = ? and state = 'queued' and requested_at < ?", s -> {
                    s.setString(1, "nobody picked it up");
                    s.setTimestamp(2, Timestamp.from(at));
                    s.setObject(3, projectId);
                    s.setTimestamp(4, Timestamp.from(queuedBefore));
                });
        int running = update("update officium_systema_sweep_request set state = 'failed', failure_reason = ?, "
                + "finished_at = ? where project_id = ? and state = 'running' and started_at < ?", s -> {
                    s.setString(1, "runner went away");
                    s.setTimestamp(2, Timestamp.from(at));
                    s.setObject(3, projectId);
                    s.setTimestamp(4, Timestamp.from(runningBefore));
                });
        return queued + running;
    }

    @Override
    public int failRunning(UUID projectId, RunnerKind kind, String runnerRef, String reason, Instant at) {
        return update("update officium_systema_sweep_request set state = 'failed', failure_reason = ?, finished_at = ? "
                + "where project_id = ? and state = 'running' and runner_kind = ? and runner_ref = ?", s -> {
                    s.setString(1, SystemaSweepRequest.boundedReason(reason));
                    s.setTimestamp(2, Timestamp.from(at));
                    s.setObject(3, projectId);
                    s.setString(4, db(kind));
                    s.setString(5, runnerRef);
                });
    }

    @Override
    public List<SystemaSweepRequest> latestPerBranch(UUID projectId) {
        return many(SELECT + " r where project_id = ? and requested_at = (select max(requested_at) from "
                + "officium_systema_sweep_request where project_id = r.project_id and branch = r.branch) "
                + "order by branch", s -> s.setObject(1, projectId));
    }

    @Override
    public List<SystemaSweepRequest> pending(UUID projectId) {
        return many(SELECT + " where project_id = ? and " + PENDING + " order by requested_at",
                s -> s.setObject(1, projectId));
    }

    private Optional<SystemaSweepRequest> pendingOf(UUID projectId, String branch) {
        return many(SELECT + " where project_id = ? and branch = ? and " + PENDING, s -> {
            s.setObject(1, projectId);
            s.setString(2, branch);
        }).stream().findFirst();
    }

    // --- plumbing -----------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface Binder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    private static String db(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static SystemaSweepRequest map(ResultSet rs) throws SQLException {
        String kind = rs.getString(5);
        Timestamp started = rs.getTimestamp(9);
        Timestamp finished = rs.getTimestamp(10);
        return new SystemaSweepRequest(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                State.valueOf(rs.getString(4).toUpperCase(Locale.ROOT)),
                kind == null ? null : RunnerKind.valueOf(kind.toUpperCase(Locale.ROOT)), rs.getString(6),
                rs.getString(7), rs.getTimestamp(8).toInstant(), started == null ? null : started.toInstant(),
                finished == null ? null : finished.toInstant(), rs.getString(11), rs.getObject(12, UUID.class));
    }

    private int update(String sql, Binder binder) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            return statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to write Systema sweep requests", ex);
        }
    }

    private List<SystemaSweepRequest> many(String sql, Binder binder) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            List<SystemaSweepRequest> rows = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    rows.add(map(rs));
                }
            }
            return rows;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read Systema sweep requests", ex);
        }
    }
}
