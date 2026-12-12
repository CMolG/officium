package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.CapabilityExecution;
import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.contexts.officium.domain.ports.CapabilityExecutionRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class JdbcCapabilityExecutionRepository implements CapabilityExecutionRepository {

    private static final String COLUMNS = "id, project_id, card_id, card_key, capability, capability_version, "
            + "approach, phase, role, actor, artifact_url, openable_by, status, cost, cost_unit, duration_ms, created_at";

    private final DataSource dataSource;

    public JdbcCapabilityExecutionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void insert(CapabilityExecution e) {
        String sql = "insert into officium_capability_execution (" + COLUMNS
                + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as jsonb), ?, ?, ?, ?, ?, ?, ?)";
        try (var connection = dataSource.getConnection(); PreparedStatement s = connection.prepareStatement(sql)) {
            s.setObject(1, e.id());
            s.setObject(2, e.projectId());
            s.setObject(3, e.cardId());
            s.setString(4, e.cardKey());
            s.setString(5, e.capability());
            s.setInt(6, e.capabilityVersion());
            s.setString(7, e.approach());
            s.setString(8, e.phase());
            s.setString(9, e.role());
            s.setString(10, OfficiumJson.writeActor(e.actor()));
            s.setString(11, e.artifactUrl());
            s.setObject(12, e.openableBy());
            s.setString(13, e.status().wire());
            s.setObject(14, e.cost(), Types.NUMERIC);
            s.setString(15, e.costUnit() == null ? null : e.costUnit().wire());
            s.setObject(16, e.durationMs(), Types.BIGINT);
            s.setTimestamp(17, Timestamp.from(e.createdAt()));
            s.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not record a capability execution", ex);
        }
    }

    @Override
    public boolean hasSucceeded(UUID projectId, UUID cardId, String phase, String capability) {
        try (var c = dataSource.getConnection();
                var s = c.prepareStatement(
                        "select exists (select 1 from officium_capability_execution where project_id = ? and card_id = ? and phase = ? and capability = ? and status = 'succeeded')")) {
            s.setObject(1, projectId);
            s.setObject(2, cardId);
            s.setString(3, phase);
            s.setString(4, capability);
            try (var rs = s.executeQuery()) {
                rs.next();
                return rs.getBoolean(1);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not check capability execution", ex);
        }
    }

    @Override
    public java.util.Set<Proof> succeeded(UUID projectId, java.util.Set<UUID> cardIds) {
        if (cardIds.isEmpty()) {
            return java.util.Set.of();
        }
        try (var c = dataSource.getConnection();
                var s = c.prepareStatement(
                        "select distinct card_id, phase, capability from officium_capability_execution where project_id = ? and card_id = any (?) and status = 'succeeded'")) {
            s.setObject(1, projectId);
            var array = c.createArrayOf("uuid", cardIds.toArray());
            try {
                s.setArray(2, array);
                java.util.Set<Proof> found = new java.util.HashSet<>();
                try (var rs = s.executeQuery()) {
                    while (rs.next()) {
                        found.add(new Proof(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)));
                    }
                }
                return found;
            } finally {
                array.free();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not read qualifying executions", ex);
        }
    }

    @Override
    public List<CapabilityExecution> list(UUID projectId, UUID cardId, int limit) {
        String sql = "select " + COLUMNS + " from officium_capability_execution where project_id = ?"
                + (cardId == null ? "" : " and card_id = ?") + " order by created_at desc, id limit ?";
        try (var connection = dataSource.getConnection(); PreparedStatement s = connection.prepareStatement(sql)) {
            int i = 1;
            s.setObject(i++, projectId);
            if (cardId != null) {
                s.setObject(i++, cardId);
            }
            s.setInt(i, limit);
            List<CapabilityExecution> out = new ArrayList<>();
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) {
                    out.add(read(rs));
                }
            }
            return out;
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not list capability executions", ex);
        }
    }

    private static CapabilityExecution read(ResultSet rs) throws SQLException {
        String unit = rs.getString("cost_unit");
        Number cost = (Number) rs.getObject("cost");
        Number duration = (Number) rs.getObject("duration_ms");
        return new CapabilityExecution(rs.getObject("id", UUID.class), rs.getObject("project_id", UUID.class),
                rs.getObject("card_id", UUID.class), rs.getString("card_key"), rs.getString("capability"),
                rs.getInt("capability_version"), rs.getString("approach"), rs.getString("phase"),
                rs.getString("role"), OfficiumJson.readActor(rs.getString("actor")), rs.getString("artifact_url"),
                rs.getObject("openable_by", UUID.class), CapabilityExecution.Status.fromWire(rs.getString("status")),
                cost == null ? null : cost.doubleValue(), unit == null ? null : SpendCapSettings.Unit.fromWire(unit),
                duration == null ? null : duration.longValue(), rs.getTimestamp("created_at").toInstant());
    }
}
