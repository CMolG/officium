package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.PathHold;
import com.javadaba.contexts.officium.domain.ProtectedPaths;
import com.javadaba.contexts.officium.domain.ports.ProtectedPathsRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Postgres adapter of {@link ProtectedPathsRepository} (card://JAVA-2159, changelog 072). */
@ApplicationScoped
public class JdbcProtectedPathsRepository implements ProtectedPathsRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String HOLD = "select id, project_id, card_id, hits, more, source, head, held_at, answer, "
            + "answered_at, note from officium_card_path_hold";

    private final DataSource dataSource;

    public JdbcProtectedPathsRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Stored> settings(UUID projectId) {
        return run("read the protected paths of " + projectId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement("select enabled, entries, version, "
                    + "updated_at, updated_by from officium_project_protected_paths where project_id = ?")) {
                statement.setObject(1, projectId);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? Optional.of(readSettings(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public boolean saveIfVersion(UUID projectId, ProtectedPaths paths, Actor updatedBy, int expectedVersion,
            Instant at) {
        String sql = expectedVersion == 0
                ? "insert into officium_project_protected_paths (enabled, entries, version, updated_at, updated_by, "
                        + "project_id) values (?, cast(? as jsonb), 1, ?, cast(? as jsonb), ?) "
                        + "on conflict (project_id) do nothing"
                : "update officium_project_protected_paths set enabled = ?, entries = cast(? as jsonb), "
                        + "version = version + 1, updated_at = ?, updated_by = cast(? as jsonb) "
                        + "where project_id = ? and version = ?";
        return run("save the protected paths of " + projectId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setBoolean(1, paths.enabled());
                statement.setString(2, entriesJson(paths.entries()));
                statement.setTimestamp(3, Timestamp.from(at));
                statement.setString(4, PrecedenceWire.actor(updatedBy));
                statement.setObject(5, projectId);
                if (expectedVersion != 0) {
                    statement.setInt(6, expectedVersion);
                }
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean insertHold(PathHold hold) {
        return run("open a path hold", connection -> {
            try (PreparedStatement statement = connection.prepareStatement("insert into officium_card_path_hold "
                    + "(id, project_id, card_id, hits, more, source, head, held_at) values "
                    + "(?, ?, ?, cast(? as jsonb), ?, ?, ?, ?) on conflict (card_id) where answer is null "
                    + "do nothing")) {
                statement.setObject(1, hold.id());
                statement.setObject(2, hold.projectId());
                statement.setObject(3, hold.cardId());
                statement.setString(4, hitsJson(hold.hits()));
                statement.setInt(5, hold.more());
                statement.setString(6, hold.source().wire());
                statement.setString(7, hold.head());
                statement.setTimestamp(8, Timestamp.from(hold.heldAt()));
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public Optional<PathHold> openHold(UUID cardId) {
        return holds(HOLD + " where card_id = ? and answer is null", cardId).stream().findFirst();
    }

    @Override
    public boolean saveAnswer(PathHold answered) {
        return run("answer a path hold", connection -> {
            try (PreparedStatement statement = connection.prepareStatement("update officium_card_path_hold "
                    + "set answer = ?, answered_at = ?, note = ? where id = ? and answer is null")) {
                statement.setString(1, answered.answer().wire());
                statement.setTimestamp(2, Timestamp.from(answered.answeredAt()));
                statement.setString(3, answered.note());
                statement.setObject(4, answered.id());
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public Set<String> allowed(UUID cardId) {
        return run("read the allowed paths of " + cardId, connection -> {
            Set<String> paths = new HashSet<>();
            try (PreparedStatement statement = connection
                    .prepareStatement("select path from officium_card_path_allowance where card_id = ?")) {
                statement.setObject(1, cardId);
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        paths.add(rs.getString(1));
                    }
                }
            }
            return paths;
        });
    }

    @Override
    public void allow(UUID cardId, List<String> paths, Actor by, Instant at) {
        run("allow paths on " + cardId, connection -> {
            try (PreparedStatement statement = connection.prepareStatement("insert into officium_card_path_allowance "
                    + "(card_id, path, allowed_by, allowed_at) values (?, ?, cast(? as jsonb), ?) "
                    + "on conflict do nothing")) {
                for (String path : paths) {
                    statement.setObject(1, cardId);
                    statement.setString(2, path);
                    statement.setString(3, PrecedenceWire.actor(by));
                    statement.setTimestamp(4, Timestamp.from(at));
                    statement.addBatch();
                }
                statement.executeBatch();
            }
            return null;
        });
    }

    @Override
    public List<PathHold> between(UUID projectId, Instant from, Instant to) {
        return holds(HOLD + " where project_id = ? and held_at >= ? and held_at < ? order by held_at desc",
                projectId, Timestamp.from(from), Timestamp.from(to));
    }

    private List<PathHold> holds(String sql, Object... params) {
        return run("read path holds", connection -> {
            List<PathHold> found = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < params.length; i++) {
                    statement.setObject(i + 1, params[i]);
                }
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        found.add(readHold(rs));
                    }
                }
            }
            return found;
        });
    }

    private static Stored readSettings(ResultSet rs) throws SQLException {
        List<ProtectedPaths.Input> entries = new ArrayList<>();
        for (JsonNode node : json(rs.getString(2))) {
            entries.add(new ProtectedPaths.Input(node.path("glob").asText(), node.path("reason").asText()));
        }
        Actor by = rs.getString(5) == null ? null : PrecedenceWire.readActor(rs.getString(5));
        return new Stored(ProtectedPaths.of(rs.getBoolean(1), entries), rs.getInt(3), rs.getTimestamp(4).toInstant(),
                by);
    }

    private static PathHold readHold(ResultSet rs) throws SQLException {
        List<ProtectedPaths.Hit> hits = new ArrayList<>();
        json(rs.getString(4)).forEach(node -> hits.add(new ProtectedPaths.Hit(node.path("path").asText(),
                node.path("glob").asText(), node.path("reason").asText())));
        String answer = rs.getString(9);
        Timestamp answeredAt = rs.getTimestamp(10);
        return new PathHold(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
                hits, rs.getInt(5), PathHold.Source.fromWire(rs.getString(6)), rs.getString(7),
                rs.getTimestamp(8).toInstant(), answer == null ? null : PathHold.Answer.fromWire(answer),
                answeredAt == null ? null : answeredAt.toInstant(), rs.getString(11));
    }

    private static String entriesJson(List<ProtectedPaths.Entry> entries) {
        ArrayNode array = MAPPER.createArrayNode();
        entries.forEach(entry -> array.addObject().put("glob", entry.glob()).put("reason", entry.reason()));
        return array.toString();
    }

    private static String hitsJson(List<ProtectedPaths.Hit> hits) {
        ArrayNode array = MAPPER.createArrayNode();
        hits.forEach(hit -> array.addObject().put("path", hit.path()).put("glob", hit.glob())
                .put("reason", hit.reason()));
        return array.toString();
    }

    private static JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (IOException ex) {
            throw new IllegalStateException("Unreadable protected paths json", ex);
        }
    }

    private interface Work<T> {
        T apply(Connection connection) throws SQLException;
    }

    private <T> T run(String what, Work<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            return work.apply(connection);
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to " + what, ex);
        }
    }
}
