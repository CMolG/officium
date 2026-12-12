package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.UnitLease;
import com.javadaba.contexts.officium.domain.ports.UnitLeaseRepository;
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
import java.util.UUID;

/** One row per held unit (card://JAVA-2188, changeset 082); the upsert is what makes the first machine win. */
@ApplicationScoped
public class JdbcUnitLeaseRepository implements UnitLeaseRepository {

    private final DataSource dataSource;

    public JdbcUnitLeaseRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean acquire(UUID projectId, String unit, String machine, Instant now, Instant expiresAt) {
        String sql = "insert into officium_unit_lease (project_id, unit_key, machine, acquired_at, expires_at) "
                + "values (?, ?, ?, ?, ?) on conflict (project_id, unit_key) do update "
                + "set machine = excluded.machine, expires_at = excluded.expires_at, "
                + "acquired_at = case when officium_unit_lease.machine = excluded.machine "
                + "then officium_unit_lease.acquired_at else excluded.acquired_at end "
                + "where officium_unit_lease.expires_at <= ? or officium_unit_lease.machine = excluded.machine";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setString(2, unit);
            statement.setString(3, machine);
            statement.setTimestamp(4, Timestamp.from(now));
            statement.setTimestamp(5, Timestamp.from(expiresAt));
            statement.setTimestamp(6, Timestamp.from(now));
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to lease " + unit + " of " + projectId, ex);
        }
    }

    @Override
    public int renew(String machine, Instant now, Instant expiresAt) {
        return update("update officium_unit_lease set expires_at = ? where machine = ? and expires_at > ?",
                Timestamp.from(expiresAt), machine, Timestamp.from(now));
    }

    @Override
    public void release(UUID projectId, String unit, String machine) {
        update("delete from officium_unit_lease where project_id = ? and unit_key = ? and machine = ?", projectId,
                unit, machine);
    }

    @Override
    public List<UnitLease> live(UUID projectId, Instant now) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select unit_key, machine, acquired_at, "
                        + "expires_at from officium_unit_lease where project_id = ? and expires_at > ?")) {
            statement.setObject(1, projectId);
            statement.setTimestamp(2, Timestamp.from(now));
            List<UnitLease> leases = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    leases.add(new UnitLease(projectId, rs.getString(1), rs.getString(2),
                            rs.getTimestamp(3).toInstant(), rs.getTimestamp(4).toInstant()));
                }
            }
            return leases;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the leases of " + projectId, ex);
        }
    }

    private int update(String sql, Object... parameters) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            return statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to write the unit leases", ex);
        }
    }
}
