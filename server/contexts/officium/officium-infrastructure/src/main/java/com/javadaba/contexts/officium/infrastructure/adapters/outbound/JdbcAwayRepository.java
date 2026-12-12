package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.Away;
import com.javadaba.contexts.officium.domain.ports.AwayRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JdbcAwayRepository implements AwayRepository {

    private final DataSource dataSource;

    public JdbcAwayRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Away> find(UUID accountId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select until_date, since, ended_at, summary_seen_at from officium_away where account_id = ?")) {
            statement.setObject(1, accountId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next()
                        ? Optional.of(new Away(rs.getObject(1, LocalDate.class), instant(rs, 2), instant(rs, 3),
                                instant(rs, 4)))
                        : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the away period of " + accountId, ex);
        }
    }

    @Override
    public void start(UUID accountId, LocalDate until, Instant since) {
        run("insert into officium_away (account_id, until_date, since) values (?, ?, ?) "
                + "on conflict (account_id) do update set until_date = excluded.until_date, since = excluded.since, "
                + "ended_at = null, summary_seen_at = null", accountId, until, Timestamp.from(since));
    }

    @Override
    public void end(UUID accountId, Instant at) {
        run("update officium_away set ended_at = ? where account_id = ? and ended_at is null",
                Timestamp.from(at), accountId);
    }

    @Override
    public boolean markSeen(UUID accountId, Away period, Instant at) {
        return run("""
                update officium_away set summary_seen_at = ?
                where account_id = ? and since = ? and until_date = ? and summary_seen_at is null
                  and ended_at is not distinct from ?
                """, Timestamp.from(at), accountId, Timestamp.from(period.since()), period.until(),
                period.endedAt() == null ? null : Timestamp.from(period.endedAt())) == 1;
    }

    private int run(String sql, Object... values) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            return statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the away period", ex);
        }
    }

    private static Instant instant(ResultSet rs, int column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
