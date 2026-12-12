package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.Card;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;

/** The card table's many-row reads and writes, kept out of {@link JdbcCardRepository}. */
final class CardBulkRows {

    private CardBulkRows() {
    }

    static List<Card> all(DataSource dataSource, UUID projectId) {
        List<Card> result = new java.util.ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select " + CardRows.COLUMNS + " from officium_card"
                                + " where project_id = ? and deleted_at is null order by card_order asc")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(CardRows.map(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read all cards for " + projectId, ex);
        }
        return result;
    }

    static List<Card> byIds(DataSource dataSource, UUID project, Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        try (var c = dataSource.getConnection();
                var s = c.prepareStatement("select " + CardRows.COLUMNS
                        + " from officium_card where project_id = ? and id = any (?)")) {
            s.setObject(1, project);
            var array = c.createArrayOf("uuid", ids.toArray());
            try {
                s.setArray(2, array);
                List<Card> found = new java.util.ArrayList<>();
                try (var rs = s.executeQuery()) {
                    while (rs.next()) {
                        found.add(CardRows.map(rs));
                    }
                }
                return found;
            } finally {
                array.free();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not read cards by id", ex);
        }
    }

    /**
     * The caller owns the {@link Connection} and its transaction, so {@link JdbcCardBatchWriter} runs this in the same
     * transaction as the comment, attachment and link batches; nothing here commits or closes it.
     */
    static void insertBatch(Connection connection, List<Card> cardsToInsert) throws SQLException {
        if (cardsToInsert.isEmpty()) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(CardRows.INSERT_SQL)) {
            for (Card card : cardsToInsert) {
                CardRows.bindInsert(connection, statement, card);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    /** card://JAVA-2666: the ids of the cards with these keys, in one query and with no row mapping. */
    static Map<String, UUID> idsByKeys(DataSource dataSource, UUID projectId, Collection<String> keys) {
        Map<String, UUID> ids = new LinkedHashMap<>();
        if (keys.isEmpty()) {
            return ids;
        }
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select key, id from officium_card where project_id = ? and key = any(?)")) {
            statement.setObject(1, projectId);
            statement.setArray(2, connection.createArrayOf("text", keys.toArray()));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    ids.put(rs.getString(1), rs.getObject(2, UUID.class));
                }
            }
            return ids;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read card ids", ex);
        }
    }
}
