package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;

/** The change marker of each of a list of cards, in one read (JAVA-1634). */
final class JdbcChangedAt {

    private JdbcChangedAt() {
    }

    static Map<UUID, Instant> byIds(DataSource dataSource, Collection<UUID> cardIds) {
        Map<UUID, Instant> result = new HashMap<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select id, changed_at from officium_card where id = any(?)")) {
            statement.setArray(1, connection.createArrayOf("uuid", cardIds.toArray()));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getObject(1, UUID.class), rs.getTimestamp(2).toInstant());
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the change marker of cards", ex);
        }
        return result;
    }
}
