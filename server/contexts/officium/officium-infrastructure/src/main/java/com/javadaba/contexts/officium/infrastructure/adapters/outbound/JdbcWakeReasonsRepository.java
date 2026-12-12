package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.WakeReasons;
import com.javadaba.contexts.officium.domain.ports.WakeReasonsRepository;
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
import java.util.Optional;
import java.util.UUID;

/**
 * One row per project (JAVA-1831, changeset 070). The reasons column is a JSON array read and written through the
 * tree model so no reflective deserialization is needed in a native build.
 */
@ApplicationScoped
public class JdbcWakeReasonsRepository implements WakeReasonsRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DataSource dataSource;

    public JdbcWakeReasonsRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Stored> find(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select reasons, version, updated_at, updated_by from officium_project_wake_reasons "
                                + "where project_id = ?")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                Actor updatedBy = rs.getString(4) == null ? null : PrecedenceWire.readActor(rs.getString(4));
                return Optional.of(new Stored(read(rs.getString(1)), rs.getInt(2), rs.getTimestamp(3).toInstant(),
                        updatedBy));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the wake reasons of " + projectId, ex);
        }
    }

    @Override
    public boolean saveIfVersion(UUID projectId, WakeReasons.Listing list, Actor updatedBy, int expectedVersion,
            Instant at) {
        String sql = expectedVersion == 0
                ? "insert into officium_project_wake_reasons (reasons, version, updated_at, updated_by, "
                        + "project_id) values (cast(? as jsonb), 1, ?, cast(? as jsonb), ?) "
                        + "on conflict (project_id) do nothing"
                : "update officium_project_wake_reasons set reasons = cast(? as jsonb), version = version + 1, "
                        + "updated_at = ?, updated_by = cast(? as jsonb) where project_id = ? and version = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, write(list));
            statement.setTimestamp(2, Timestamp.from(at));
            statement.setString(3, PrecedenceWire.actor(updatedBy));
            statement.setObject(4, projectId);
            if (expectedVersion != 0) {
                statement.setInt(5, expectedVersion);
            }
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the wake reasons of " + projectId, ex);
        }
    }

    static String write(WakeReasons.Listing list) {
        ArrayNode array = MAPPER.createArrayNode();
        list.reasons().forEach(r -> array.addObject().put("id", r.id()).put("name", r.name()).put("hint", r.hint()));
        try {
            return MAPPER.writeValueAsString(array);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to write the wake reasons", ex);
        }
    }

    static WakeReasons.Listing read(String json) {
        try {
            List<WakeReasons.Reason> reasons = new ArrayList<>();
            for (JsonNode node : MAPPER.readTree(json)) {
                reasons.add(new WakeReasons.Reason(node.path("id").asText(), node.path("name").asText(),
                        node.path("hint").asText("")));
            }
            return new WakeReasons.Listing(List.copyOf(reasons));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unreadable wake reasons", ex);
        }
    }
}
