package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.CardRestrictionRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class JdbcCardRestrictionRepository implements CardRestrictionRepository {

    private final DataSource dataSource;

    public JdbcCardRestrictionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Map<UUID, Lift> liftedAmong(Collection<UUID> cardIds) {
        Map<UUID, Lift> lifts = new HashMap<>();
        if (cardIds.isEmpty()) {
            return lifts;
        }
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select card_id, lifted_by, lifted_at from officium_card_restriction_lift "
                                + "where card_id = any (?)")) {
            statement.setArray(1, connection.createArrayOf("uuid", cardIds.toArray()));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    UUID cardId = rows.getObject(1, UUID.class);
                    lifts.put(cardId, new Lift(cardId, rows.getObject(2, UUID.class),
                            rows.getTimestamp(3).toInstant()));
                }
            }
            return lifts;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the restriction lifts", ex);
        }
    }

    @Override
    public void lift(Lift lift) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into officium_card_restriction_lift (card_id, lifted_by, lifted_at) "
                                + "values (?, ?, ?) on conflict (card_id) do nothing")) {
            statement.setObject(1, lift.cardId());
            statement.setObject(2, lift.liftedBy());
            statement.setTimestamp(3, Timestamp.from(lift.liftedAt()));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to lift the restriction", ex);
        }
    }

    @Override
    public void restore(UUID cardId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "delete from officium_card_restriction_lift where card_id = ?")) {
            statement.setObject(1, cardId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to restore the restriction", ex);
        }
    }
}
