package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ports.ProjectSharingRepository;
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

/** One row per project (JAVA-1929, changeset 086); the same version discipline as the wake reasons' row. */
@ApplicationScoped
public class JdbcProjectSharingRepository implements ProjectSharingRepository {

    private final DataSource dataSource;

    public JdbcProjectSharingRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Stored> find(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select show_who, version, updated_at, updated_by from officium_project_sharing "
                                + "where project_id = ?")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                Actor updatedBy = rs.getString(4) == null ? null : PrecedenceWire.readActor(rs.getString(4));
                return Optional.of(new Stored(rs.getBoolean(1), rs.getInt(2), rs.getTimestamp(3).toInstant(),
                        updatedBy));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the sharing of " + projectId, ex);
        }
    }

    @Override
    public boolean saveIfVersion(UUID projectId, boolean showWho, Actor updatedBy, int expectedVersion, Instant at) {
        String sql = expectedVersion == 0
                ? "insert into officium_project_sharing (show_who, version, updated_at, updated_by, project_id) "
                        + "values (?, 1, ?, cast(? as jsonb), ?) on conflict (project_id) do nothing"
                : "update officium_project_sharing set show_who = ?, version = version + 1, updated_at = ?, "
                        + "updated_by = cast(? as jsonb) where project_id = ? and version = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, showWho);
            statement.setTimestamp(2, Timestamp.from(at));
            statement.setString(3, PrecedenceWire.actor(updatedBy));
            statement.setObject(4, projectId);
            if (expectedVersion != 0) {
                statement.setInt(5, expectedVersion);
            }
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the sharing of " + projectId, ex);
        }
    }
}
