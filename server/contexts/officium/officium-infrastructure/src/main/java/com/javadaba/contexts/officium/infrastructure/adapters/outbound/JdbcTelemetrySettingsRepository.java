package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.TelemetrySettings;
import com.javadaba.contexts.officium.domain.ports.TelemetrySettingsRepository;
import com.javadaba.platform.secrets.SecretMapCodec;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A project's trace export settings, {@code officium_telemetry_settings} (card://JAVA-2160, changeset 078). The
 * collector headers are sealed with SecretBox before they reach the row and are never logged.
 */
@ApplicationScoped
public class JdbcTelemetrySettingsRepository implements TelemetrySettingsRepository {

    private static final String COLUMNS = "select project_id, endpoint, headers_secret, exported_until, "
            + "last_attempt_at, last_status, last_error, updated_at, updated_by from officium_telemetry_settings ";

    private static final String UPSERT = "insert into officium_telemetry_settings (project_id, endpoint, "
            + "headers_secret, exported_until, last_attempt_at, last_status, last_error, updated_at, updated_by) "
            + "values (?, ?, ?, ?, ?, ?, ?, ?, ?) on conflict (project_id) do update set endpoint = excluded.endpoint, "
            + "headers_secret = excluded.headers_secret, exported_until = excluded.exported_until, "
            + "last_attempt_at = excluded.last_attempt_at, last_status = excluded.last_status, "
            + "last_error = excluded.last_error, updated_at = excluded.updated_at, updated_by = excluded.updated_by";

    private final DataSource dataSource;
    private final SecretMapCodec codec;

    public JdbcTelemetrySettingsRepository(DataSource dataSource, SecretMapCodec codec) {
        this.dataSource = dataSource;
        this.codec = codec;
    }

    @Override
    public Optional<TelemetrySettings> find(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(COLUMNS + "where project_id = ?")) {
            statement.setObject(1, projectId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(read(rows)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the telemetry settings of " + projectId, ex);
        }
    }

    @Override
    public List<TelemetrySettings> listAll() {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(COLUMNS + "order by project_id");
                ResultSet rows = statement.executeQuery()) {
            List<TelemetrySettings> all = new ArrayList<>();
            while (rows.next()) {
                all.add(read(rows));
            }
            return all;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the telemetry settings", ex);
        }
    }

    @Override
    public void save(TelemetrySettings s) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(UPSERT)) {
            statement.setObject(1, s.projectId());
            statement.setString(2, s.endpoint());
            statement.setString(3, s.headers().isEmpty() ? null : codec.encrypt(s.headers()));
            statement.setTimestamp(4, Timestamp.from(s.exportedUntil()));
            statement.setTimestamp(5, s.lastAttemptAt() == null ? null : Timestamp.from(s.lastAttemptAt()));
            statement.setObject(6, s.lastStatus());
            statement.setString(7, s.lastError());
            statement.setTimestamp(8, Timestamp.from(s.updatedAt()));
            statement.setObject(9, s.updatedBy());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the telemetry settings of " + s.projectId(), ex);
        }
    }

    @Override
    public void delete(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection
                        .prepareStatement("delete from officium_telemetry_settings where project_id = ?")) {
            statement.setObject(1, projectId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to delete the telemetry settings of " + projectId, ex);
        }
    }

    private TelemetrySettings read(ResultSet rows) throws SQLException {
        String secret = rows.getString("headers_secret");
        Timestamp attempt = rows.getTimestamp("last_attempt_at");
        Map<String, String> headers = secret == null ? Map.of() : codec.decrypt(secret);
        return new TelemetrySettings(rows.getObject("project_id", UUID.class), rows.getString("endpoint"), headers,
                rows.getTimestamp("exported_until").toInstant(), attempt == null ? null : attempt.toInstant(),
                (Integer) rows.getObject("last_status"), rows.getString("last_error"),
                rows.getTimestamp("updated_at").toInstant(), rows.getObject("updated_by", UUID.class));
    }
}
