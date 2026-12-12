package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.QuotaReading;
import com.javadaba.contexts.officium.domain.ports.QuotaReadingRepository;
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

/** card://JAVA-1845: the quota readings table. */
@ApplicationScoped
public class JdbcQuotaReadingRepository implements QuotaReadingRepository {

    private final DataSource dataSource;

    public JdbcQuotaReadingRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void replaceForSession(UUID accountId, String sessionRef, List<QuotaReading> readings) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement delete = connection.prepareStatement(
                    "delete from officium_quota_reading where account_id = ? and session_ref is not distinct from ?");
                    PreparedStatement insert = connection.prepareStatement("insert into officium_quota_reading "
                            + "(id, account_id, session_ref, at, five_hour_pct, five_hour_resets_at, seven_day_pct, "
                            + "seven_day_resets_at) values (?, ?, ?, ?, ?, ?, ?, ?)")) {
                delete.setObject(1, accountId);
                delete.setString(2, sessionRef);
                delete.executeUpdate();
                for (QuotaReading reading : readings) {
                    insert.setObject(1, UUID.randomUUID());
                    insert.setObject(2, accountId);
                    insert.setString(3, sessionRef);
                    insert.setTimestamp(4, Timestamp.from(reading.at()));
                    insert.setObject(5, reading.fiveHourPct());
                    insert.setTimestamp(6, timestamp(reading.fiveHourResetsAt()));
                    insert.setObject(7, reading.sevenDayPct());
                    insert.setTimestamp(8, timestamp(reading.sevenDayResetsAt()));
                    insert.addBatch();
                }
                insert.executeBatch();
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to replace the quota readings of " + sessionRef, ex);
        }
    }

    @Override
    public List<QuotaReading> listByAccountAndRange(UUID accountId, Instant from, Instant to) {
        List<QuotaReading> result = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select at, five_hour_pct, "
                        + "five_hour_resets_at, seven_day_pct, seven_day_resets_at from officium_quota_reading "
                        + "where account_id = ? and at >= ? and at < ? order by at")) {
            statement.setObject(1, accountId);
            statement.setTimestamp(2, Timestamp.from(from));
            statement.setTimestamp(3, Timestamp.from(to));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(new QuotaReading(rs.getTimestamp("at").toInstant(),
                            rs.getObject("five_hour_pct", Double.class), instant(rs, "five_hour_resets_at"),
                            rs.getObject("seven_day_pct", Double.class), instant(rs, "seven_day_resets_at")));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the quota readings of " + accountId, ex);
        }
        return result;
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
