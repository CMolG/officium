package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

/** Writes one card's rank inside a caller's transaction. */
final class JdbcCardRank {

    private JdbcCardRank() {
    }

    static void set(Connection connection, UUID cardId, int rank) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "update officium_card set rank = ? where id = ?")) {
            statement.setInt(1, rank);
            statement.setObject(2, cardId);
            statement.executeUpdate();
        }
    }
}
