package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.HeartbeatPending;
import com.javadaba.contexts.officium.domain.ports.HeartbeatPendingRepository;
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

@ApplicationScoped
public class JdbcHeartbeatPendingRepository implements HeartbeatPendingRepository {

    private final DataSource dataSource;

    public JdbcHeartbeatPendingRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void save(HeartbeatPending pending) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("insert into officium_heartbeat_pending "
                        + "(id, token_hash, pairing_hash, machine, expires_at, created_at) values (?, ?, ?, ?, ?, ?)")) {
            statement.setObject(1, pending.id());
            statement.setString(2, pending.tokenHash());
            statement.setString(3, pending.pairingHash());
            statement.setString(4, pending.machine());
            statement.setTimestamp(5, Timestamp.from(pending.expiresAt()));
            statement.setTimestamp(6, Timestamp.from(pending.createdAt()));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save a pending heartbeat token", ex);
        }
    }

    @Override
    public Optional<HeartbeatPending> take(String pairingHash, Instant now) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("delete from officium_heartbeat_pending "
                        + "where pairing_hash = ? and expires_at > ? "
                        + "returning id, token_hash, machine, expires_at, created_at")) {
            statement.setString(1, pairingHash);
            statement.setTimestamp(2, Timestamp.from(now));
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next()
                        ? Optional.of(new HeartbeatPending(rs.getObject("id", UUID.class), rs.getString("token_hash"),
                                pairingHash, rs.getString("machine"), rs.getTimestamp("expires_at").toInstant(),
                                rs.getTimestamp("created_at").toInstant()))
                        : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to take a pending heartbeat token", ex);
        }
    }

    @Override
    public int countLive(Instant now) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select count(*) from officium_heartbeat_pending where expires_at > ?")) {
            statement.setTimestamp(1, Timestamp.from(now));
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to count the pending heartbeat tokens", ex);
        }
    }

    @Override
    public void deleteExpired(Instant now) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "delete from officium_heartbeat_pending where expires_at <= ?")) {
            statement.setTimestamp(1, Timestamp.from(now));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to sweep lapsed pending heartbeat tokens", ex);
        }
    }
}
