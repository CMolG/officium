package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.CapabilityRule;
import com.javadaba.contexts.officium.domain.ports.CapabilityRuleRepository;
import jakarta.enterprise.context.ApplicationScoped;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JdbcCapabilityRuleRepository implements CapabilityRuleRepository {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource dataSource;
    public JdbcCapabilityRuleRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Stored> find(UUID projectId) {
        try (var c = dataSource.getConnection();
                var s = c.prepareStatement(
                        "select rules, version, updated_at from officium_project_capability_rules where project_id = ?")) {
            s.setObject(1, projectId);
            try (var rs = s.executeQuery()) {
                return rs.next()
                        ? Optional.of(new Stored(read(rs.getString(1)), rs.getInt(2), rs.getTimestamp(3).toInstant()))
                        : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not read capability rules", ex);
        }
    }

    @Override
    public boolean saveIfVersion(UUID projectId, List<CapabilityRule> rules, Actor actor, int version, Instant at) {
        String sql = version == 0
                ? "insert into officium_project_capability_rules (rules, updated_at, updated_by, project_id, version) values (cast(? as jsonb), ?, cast(? as jsonb), ?, 1) on conflict (project_id) do nothing"
                : "update officium_project_capability_rules set rules = cast(? as jsonb), updated_at = ?, updated_by = cast(? as jsonb), version = version + 1 where project_id = ? and version = ?";
        try (var c = dataSource.getConnection(); var s = c.prepareStatement(sql)) {
            var array = JSON.createArrayNode();
            for (CapabilityRule r : rules) {
                var node = array.addObject().put("name", r.name()).put("phase", r.phase()).put("capability",
                        r.capability());
                if (r.category() != null) {
                    node.put("category", r.category());
                }
                if (r.signal() != null) {
                    node.put("signal", r.signal());
                }
            }
            s.setString(1, array.toString());
            s.setTimestamp(2, Timestamp.from(at));
            s.setString(3, PrecedenceWire.actor(actor));
            s.setObject(4, projectId);
            if (version != 0) {
                s.setInt(5, version);
            }
            return s.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not save capability rules", ex);
        }
    }

    @Override
    public void hold(UUID projectId, UUID cardId, String phase) {
        try (var c = dataSource.getConnection();
                var s = c.prepareStatement(
                        "insert into officium_capability_hold (project_id, card_id, phase) values (?, ?, ?) on conflict (project_id, card_id) do update set phase = excluded.phase")) {
            s.setObject(1, projectId);
            s.setObject(2, cardId);
            s.setString(3, phase);
            s.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not hold capability exit", ex);
        }
    }

    @Override
    public List<Hold> holds(UUID projectId) {
        try (var c = dataSource.getConnection();
                var s = c.prepareStatement(
                        "select card_id, phase from officium_capability_hold where project_id = ?")) {
            s.setObject(1, projectId);
            List<Hold> out = new ArrayList<>();
            try (var rs = s.executeQuery()) {
                while (rs.next()) {
                    out.add(new Hold(rs.getObject(1, UUID.class), rs.getString(2)));
                }
            }
            return out;
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not read capability holds", ex);
        }
    }

    private static List<CapabilityRule> read(String raw) {
        try {
            List<CapabilityRule> out = new ArrayList<>();
            for (JsonNode n : JSON.readTree(raw)) {
                out.add(new CapabilityRule(n.path("name").asText(), n.path("phase").asText(),
                        n.hasNonNull("category") ? n.get("category").asText() : null,
                        n.hasNonNull("signal") ? n.get("signal").asText() : null, n.path("capability").asText()));
            }
            return List.copyOf(out);
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Unreadable capability rules", ex);
        }
    }
}
