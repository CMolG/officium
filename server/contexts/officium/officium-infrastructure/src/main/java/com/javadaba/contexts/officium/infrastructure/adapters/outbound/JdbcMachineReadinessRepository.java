package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.MachineReadinessRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@ApplicationScoped
public class JdbcMachineReadinessRepository implements MachineReadinessRepository {

    private final DataSource dataSource;

    public JdbcMachineReadinessRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Atom ids are lowercase words and hyphens, so a comma is a safe separator. */
    @Override
    public void record(UUID accountId, String machine, Set<String> ready, Instant at) {
        String sql = "insert into officium_machine_readiness (account_id, machine, ready_capabilities, reported_at) "
                + "values (?, ?, ?, ?) on conflict (account_id, machine) do update "
                + "set ready_capabilities = excluded.ready_capabilities, reported_at = excluded.reported_at";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, accountId);
            statement.setString(2, machine);
            statement.setString(3, String.join(",", new TreeSet<>(ready)));
            statement.setTimestamp(4, Timestamp.from(at));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to record the readiness of " + machine, ex);
        }
    }

    @Override
    public Optional<Set<String>> find(UUID accountId, String machine) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select ready_capabilities from officium_machine_readiness where account_id = ? and machine = ?")) {
            statement.setObject(1, accountId);
            statement.setString(2, machine);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                String joined = rs.getString(1);
                return Optional.of(joined.isEmpty() ? Set.of() : Set.copyOf(Arrays.asList(joined.split(","))));
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the readiness of " + machine, ex);
        }
    }
}
