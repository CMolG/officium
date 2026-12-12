package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.contexts.officium.domain.ports.SpendCapRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** One settings row per project and one override row per card (changeset 070); the defaults are a JSON object read
 *  through the tree model, so a native build needs no reflection. */
@ApplicationScoped
public class JdbcSpendCapRepository implements SpendCapRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DataSource dataSource;

    public JdbcSpendCapRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Stored> settings(UUID projectId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select enabled, unit, quota_usd, "
                        + "defaults::text, version, updated_at, updated_by::text "
                        + "from officium_project_spend_caps where project_id = ?")) {
            statement.setObject(1, projectId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(read(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the spend caps of " + projectId, ex);
        }
    }

    @Override
    public boolean saveSettingsIfVersion(UUID projectId, SpendCapSettings settings, Actor updatedBy,
            int expectedVersion, Instant at) {
        String sql = expectedVersion == 0
                ? "insert into officium_project_spend_caps (enabled, unit, quota_usd, defaults, version, updated_at, "
                        + "updated_by, project_id) values (?, ?, ?, cast(? as jsonb), 1, ?, cast(? as jsonb), ?) "
                        + "on conflict (project_id) do nothing"
                : "update officium_project_spend_caps set enabled = ?, unit = ?, quota_usd = ?, "
                        + "defaults = cast(? as jsonb), version = version + 1, updated_at = ?, "
                        + "updated_by = cast(? as jsonb) where project_id = ? and version = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, settings.enabled());
            statement.setString(2, settings.unit().wire());
            statement.setObject(3, settings.quotaUsd());
            statement.setString(4, defaults(settings.defaults()));
            statement.setTimestamp(5, Timestamp.from(at));
            statement.setString(6, PrecedenceWire.actor(updatedBy));
            statement.setObject(7, projectId);
            if (expectedVersion != 0) {
                statement.setInt(8, expectedVersion);
            }
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the spend caps of " + projectId, ex);
        }
    }

    @Override
    public Optional<Double> cardCap(UUID cardId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection
                        .prepareStatement("select amount from officium_card_spend_cap where card_id = ?")) {
            statement.setObject(1, cardId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(rs.getDouble(1)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the spend cap of card " + cardId, ex);
        }
    }

    @Override
    public void setCardCap(UUID cardId, double amount, Actor setBy, Instant at) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("insert into officium_card_spend_cap "
                        + "(card_id, amount, set_by, set_at) values (?, ?, cast(? as jsonb), ?) "
                        + "on conflict (card_id) do update set amount = excluded.amount, set_by = excluded.set_by, "
                        + "set_at = excluded.set_at")) {
            statement.setObject(1, cardId);
            statement.setDouble(2, amount);
            statement.setString(3, PrecedenceWire.actor(setBy));
            statement.setTimestamp(4, Timestamp.from(at));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to set the spend cap of card " + cardId, ex);
        }
    }

    private static Stored read(ResultSet rs) throws SQLException {
        double quota = rs.getDouble(3);
        Double quotaUsd = rs.wasNull() ? null : quota;
        Map<String, Double> defaults = new LinkedHashMap<>();
        try {
            JsonNode node = MAPPER.readTree(rs.getString(4));
            node.fields().forEachRemaining(entry -> defaults.put(entry.getKey(), entry.getValue().asDouble()));
        } catch (IOException ex) {
            throw new IllegalStateException("Unreadable spend cap defaults", ex);
        }
        Actor updatedBy = rs.getString(7) == null ? null : PrecedenceWire.readActor(rs.getString(7));
        return new Stored(new SpendCapSettings(rs.getBoolean(1), SpendCapSettings.Unit.fromWire(rs.getString(2)),
                quotaUsd, defaults), rs.getInt(5), rs.getTimestamp(6).toInstant(), updatedBy);
    }

    private static String defaults(Map<String, Double> defaults) {
        ObjectNode node = MAPPER.createObjectNode();
        defaults.forEach(node::put);
        return node.toString();
    }
}
