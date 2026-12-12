package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.UsageReportLedger;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

/**
 * One row per reporting session (card://JAVA-2603, changeset 091). The conditional upsert is what keeps the highest
 * sequence: a report of a lower or equal number updates no row, so it is refused atomically.
 */
@ApplicationScoped
public class JdbcUsageReportLedger implements UsageReportLedger {

    private final DataSource dataSource;

    public JdbcUsageReportLedger(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean advance(String sessionRef, long seq, int unknownTracks, Instant at) {
        String sql = "insert into officium_session_usage_report (session_ref, seq, unknown_tracks, reported_at) "
                + "values (?, ?, ?, ?) on conflict (session_ref) do update "
                + "set seq = excluded.seq, unknown_tracks = excluded.unknown_tracks, "
                + "reported_at = excluded.reported_at where officium_session_usage_report.seq < excluded.seq";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, sessionRef);
            statement.setLong(2, seq);
            statement.setInt(3, unknownTracks);
            statement.setTimestamp(4, Timestamp.from(at));
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to record the usage report of " + sessionRef, ex);
        }
    }

    @Override
    public int pendingSince(Instant since) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select count(*) from "
                        + "officium_session_usage_report where unknown_tracks > 0 and reported_at >= ?")) {
            statement.setTimestamp(1, Timestamp.from(since));
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to count the pending usage reports", ex);
        }
    }
}
