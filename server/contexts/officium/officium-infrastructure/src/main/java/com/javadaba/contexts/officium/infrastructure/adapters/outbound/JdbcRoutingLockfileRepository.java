package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.RoutingLockfileRepository;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile;
import com.javadaba.contexts.officium.domain.routing.RoutingProfile;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** One row per compiled lockfile (card://JAVA-2608, changeset 092): the document, its cells' hysteresis, its status. */
@ApplicationScoped
public class JdbcRoutingLockfileRepository implements RoutingLockfileRepository {

    private final DataSource dataSource;

    public JdbcRoutingLockfileRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean insert(UUID projectId, Stored stored) {
        RoutingLockfile lock = stored.lockfile();
        String sql = "insert into officium_routing_lockfile (project_id, profile, version, status, body, states, "
                + "created_at) values (?, ?, ?, ?, cast(? as jsonb), cast(? as jsonb), ?) "
                + "on conflict (project_id, profile, version) do nothing";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setString(2, lock.profile().wire());
            statement.setString(3, lock.version().toString());
            statement.setString(4, lock.status().name().toLowerCase(Locale.ROOT));
            statement.setString(5, RoutingLockfileJson.write(lock));
            statement.setString(6, RoutingLockfileJson.writeStates(stored.states()));
            statement.setTimestamp(7, Timestamp.from(stored.createdAt()));
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to store " + lock.ref() + " of " + projectId, ex);
        }
    }

    @Override
    public List<Stored> list(UUID projectId, RoutingProfile profile) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select status, body::text, states::text, "
                        + "created_at from officium_routing_lockfile where project_id = ? and profile = ?")) {
            statement.setObject(1, projectId);
            statement.setString(2, profile.wire());
            List<Stored> out = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    RoutingLockfile body = RoutingLockfileJson.read(rs.getString(2));
                    RoutingLockfile.Status status = RoutingLockfile.Status
                            .valueOf(rs.getString(1).toUpperCase(Locale.ROOT));
                    out.add(new Stored(new RoutingLockfile(body.profile(), body.version(), body.parentVersion(),
                            body.anchorRef(), body.matrixHash(), body.policyHash(), status, body.cells(),
                            body.promotable()), RoutingLockfileJson.readStates(rs.getString(3)),
                            rs.getTimestamp(4).toInstant()));
                }
            }
            out.sort(Comparator.comparing((Stored s) -> s.lockfile().version()).reversed());
            return out;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the routing lockfiles of " + projectId, ex);
        }
    }

    @Override
    public boolean moveStatus(UUID projectId, RoutingProfile profile, RoutingLockfile.SemVer version,
            RoutingLockfile.Status from, RoutingLockfile.Status to) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("update officium_routing_lockfile set "
                        + "status = ? where project_id = ? and profile = ? and version = ? and status = ?")) {
            statement.setString(1, to.name().toLowerCase(Locale.ROOT));
            statement.setObject(2, projectId);
            statement.setString(3, profile.wire());
            statement.setString(4, version.toString());
            statement.setString(5, from.name().toLowerCase(Locale.ROOT));
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to move " + profile.wire() + "@" + version, ex);
        }
    }
}
