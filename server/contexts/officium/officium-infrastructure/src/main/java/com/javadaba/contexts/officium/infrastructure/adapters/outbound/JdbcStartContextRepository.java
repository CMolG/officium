package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.SessionStart;
import com.javadaba.contexts.officium.domain.SessionStart.ToolSurface;
import com.javadaba.contexts.officium.domain.StartAlarm;
import com.javadaba.contexts.officium.domain.StartContextCanary;
import com.javadaba.contexts.officium.domain.ports.StartContextRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** card://JAVA-1854: the session start and canary alarm tables. */
@ApplicationScoped
public class JdbcStartContextRepository implements StartContextRepository {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<List<ToolSurface>> TOOLS = new TypeReference<>() {
    };
    private static final String ALARM_COLUMNS = "id, project_id, machine, kind, raised_at, jump_start, "
            + "baseline_tokens, window_tokens, from_versions, to_versions, card_id";

    private final DataSource dataSource;

    public JdbcStartContextRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void upsert(SessionStart start) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("insert into officium_session_start "
                        + "(project_id, session_ref, machine, kind, client_version, model, input_tokens, "
                        + "cache_read_tokens, cache_write_5m_tokens, cache_write_1h_tokens, tool_surface, started_at) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as jsonb), ?) "
                        + "on conflict (project_id, session_ref) do update set machine = excluded.machine, "
                        + "kind = excluded.kind, client_version = excluded.client_version, model = excluded.model, "
                        + "input_tokens = excluded.input_tokens, cache_read_tokens = excluded.cache_read_tokens, "
                        + "cache_write_5m_tokens = excluded.cache_write_5m_tokens, "
                        + "cache_write_1h_tokens = excluded.cache_write_1h_tokens, "
                        + "tool_surface = excluded.tool_surface, started_at = excluded.started_at")) {
            statement.setObject(1, start.projectId());
            statement.setString(2, start.sessionRef());
            statement.setString(3, start.machine());
            statement.setString(4, start.kind());
            statement.setString(5, start.clientVersion());
            statement.setString(6, start.model());
            statement.setLong(7, start.inputTokens());
            statement.setLong(8, start.cacheReadTokens());
            statement.setLong(9, start.cacheWrite5mTokens());
            statement.setLong(10, start.cacheWrite1hTokens());
            statement.setString(11, start.tools() == null ? null : JSON.writeValueAsString(start.tools()));
            statement.setTimestamp(12, Timestamp.from(start.startedAt()));
            statement.executeUpdate();
        } catch (SQLException | JsonProcessingException ex) {
            throw new IllegalStateException("Unable to store the start context of " + start.sessionRef(), ex);
        }
    }

    @Override
    public List<SessionStart> list(UUID projectId, String machine, String kind, Instant from, Instant to,
            int limit) {
        List<SessionStart> result = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select project_id, session_ref, machine, "
                        + "kind, client_version, model, input_tokens, cache_read_tokens, cache_write_5m_tokens, "
                        + "cache_write_1h_tokens, cast(tool_surface as text) as tools, started_at "
                        + "from officium_session_start where project_id = ? and started_at >= ? and started_at < ? "
                        + "and (cast(? as text) is null or machine = ?) and (cast(? as text) is null or kind = ?) "
                        + "order by started_at desc limit ?")) {
            statement.setObject(1, projectId);
            statement.setTimestamp(2, Timestamp.from(from));
            statement.setTimestamp(3, Timestamp.from(to));
            statement.setString(4, machine);
            statement.setString(5, machine);
            statement.setString(6, kind);
            statement.setString(7, kind);
            statement.setInt(8, limit);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String tools = rs.getString("tools");
                    result.add(new SessionStart(rs.getObject("project_id", UUID.class), rs.getString("session_ref"),
                            rs.getString("machine"), rs.getString("kind"), rs.getString("client_version"),
                            rs.getString("model"), rs.getLong("input_tokens"), rs.getLong("cache_read_tokens"),
                            rs.getLong("cache_write_5m_tokens"), rs.getLong("cache_write_1h_tokens"),
                            tools == null ? null : JSON.readValue(tools, TOOLS),
                            rs.getTimestamp("started_at").toInstant()));
                }
            }
        } catch (SQLException | JsonProcessingException ex) {
            throw new IllegalStateException("Unable to list the start contexts of " + projectId, ex);
        }
        return result;
    }

    @Override
    public void insertAlarm(StartAlarm alarm) {
        StartContextCanary.Alarm jump = alarm.alarm();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("insert into officium_start_context_alarm ("
                        + ALARM_COLUMNS + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            statement.setObject(1, alarm.id());
            statement.setObject(2, alarm.projectId());
            statement.setString(3, alarm.machine());
            statement.setString(4, alarm.kind());
            statement.setTimestamp(5, Timestamp.from(alarm.raisedAt()));
            statement.setTimestamp(6, Timestamp.from(jump.jumpStart()));
            statement.setLong(7, jump.baselineTokens());
            statement.setLong(8, jump.windowTokens());
            statement.setString(9, String.join(",", jump.fromVersions()));
            statement.setString(10, String.join(",", jump.toVersions()));
            statement.setObject(11, alarm.cardId());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to store the start-context alarm of " + alarm.projectId(), ex);
        }
    }

    @Override
    public Optional<StartAlarm> lastAlarm(UUID projectId, String machine, String kind) {
        List<StartAlarm> found = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select " + ALARM_COLUMNS
                        + " from officium_start_context_alarm where project_id = ? and machine = ? and kind = ? "
                        + "order by raised_at desc limit 1")) {
            statement.setObject(1, projectId);
            statement.setString(2, machine);
            statement.setString(3, kind);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    found.add(alarm(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the start-context alarms of " + projectId, ex);
        }
        return found.stream().findFirst();
    }

    @Override
    public List<StartAlarm> alarms(UUID projectId, String machine, String kind, Instant from, Instant to) {
        List<StartAlarm> result = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select " + ALARM_COLUMNS
                        + " from officium_start_context_alarm where project_id = ? and raised_at >= ? "
                        + "and raised_at < ? and (cast(? as text) is null or machine = ?) "
                        + "and (cast(? as text) is null or kind = ?) order by raised_at desc")) {
            statement.setObject(1, projectId);
            statement.setTimestamp(2, Timestamp.from(from));
            statement.setTimestamp(3, Timestamp.from(to));
            statement.setString(4, machine);
            statement.setString(5, machine);
            statement.setString(6, kind);
            statement.setString(7, kind);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(alarm(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the start-context alarms of " + projectId, ex);
        }
        return result;
    }

    private static StartAlarm alarm(ResultSet rs) throws SQLException {
        return new StartAlarm(rs.getObject("id", UUID.class), rs.getObject("project_id", UUID.class),
                rs.getString("machine"), rs.getString("kind"), rs.getTimestamp("raised_at").toInstant(),
                new StartContextCanary.Alarm(rs.getTimestamp("jump_start").toInstant(), rs.getLong("baseline_tokens"),
                        rs.getLong("window_tokens"), versions(rs.getString("from_versions")),
                        versions(rs.getString("to_versions"))),
                rs.getObject("card_id", UUID.class));
    }

    private static List<String> versions(String joined) {
        return joined == null || joined.isBlank() ? List.of() : Arrays.asList(joined.split(","));
    }
}
