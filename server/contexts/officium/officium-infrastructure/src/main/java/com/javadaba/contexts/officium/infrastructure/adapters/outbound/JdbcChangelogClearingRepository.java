package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ports.ChangelogClearingRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** One row per project (JAVA-2212, changeset 071). */
@ApplicationScoped
public class JdbcChangelogClearingRepository implements ChangelogClearingRepository {

    private final DataSource dataSource;

    public JdbcChangelogClearingRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Stored> find(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select enabled, version, updated_at from officium_project_changelog_clearing "
                                + "where project_id = ?")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next()
                        ? Optional.of(new Stored(rs.getBoolean(1), rs.getInt(2), rs.getTimestamp(3).toInstant()))
                        : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the changelog clearing of " + projectId, ex);
        }
    }

    @Override
    public boolean saveIfVersion(UUID projectId, boolean enabled, Actor updatedBy, int expectedVersion, Instant at) {
        String sql = expectedVersion == 0
                ? "insert into officium_project_changelog_clearing (enabled, version, updated_at, updated_by, "
                        + "project_id) values (?, 1, ?, cast(? as jsonb), ?) on conflict (project_id) do nothing"
                : "update officium_project_changelog_clearing set enabled = ?, version = version + 1, "
                        + "updated_at = ?, updated_by = cast(? as jsonb) where project_id = ? and version = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, enabled);
            statement.setTimestamp(2, Timestamp.from(at));
            statement.setString(3, PrecedenceWire.actor(updatedBy));
            statement.setObject(4, projectId);
            if (expectedVersion != 0) {
                statement.setInt(5, expectedVersion);
            }
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the changelog clearing of " + projectId, ex);
        }
    }
}
