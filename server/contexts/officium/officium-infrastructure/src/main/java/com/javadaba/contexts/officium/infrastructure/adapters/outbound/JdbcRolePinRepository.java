package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.ports.RolePinRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Role pins (card://JAVA-405): {@code officium_card_role_pin}; the move releases them in its own transaction. */
@ApplicationScoped
public class JdbcRolePinRepository implements RolePinRepository {

    private static final String SELECT = "select card_id, phase, role_id, version, source, pinned_at, "
            + "pinned_by_account from officium_card_role_pin ";

    private final DataSource dataSource;

    public JdbcRolePinRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Pin> find(UUID cardId, Phase phase, String roleId) {
        return query(SELECT + "where card_id = ? and phase = ? and role_id = ?", cardId, phase.wire(), roleId)
                .stream().findFirst();
    }

    @Override
    public Pin insertIfAbsent(Pin pin) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("insert into officium_card_role_pin "
                        + "(card_id, phase, role_id, version, source, pinned_at, pinned_by_account) "
                        + "values (?, ?, ?, ?, ?, ?, ?) on conflict (card_id, phase, role_id) do nothing")) {
            statement.setObject(1, pin.cardId());
            statement.setString(2, pin.phase().wire());
            statement.setString(3, pin.roleId());
            statement.setInt(4, pin.version());
            statement.setString(5, pin.source());
            statement.setTimestamp(6, Timestamp.from(pin.pinnedAt()));
            statement.setObject(7, pin.pinnedByAccount());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to pin role " + pin.roleId() + " on card " + pin.cardId(), ex);
        }
        return find(pin.cardId(), pin.phase(), pin.roleId()).orElse(pin);
    }

    @Override
    public List<Pin> listByCard(UUID cardId) {
        return query(SELECT + "where card_id = ? order by phase, role_id", cardId);
    }

    private List<Pin> query(String sql, Object... params) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setObject(i + 1, params[i]);
            }
            try (ResultSet rows = statement.executeQuery()) {
                List<Pin> pins = new ArrayList<>();
                while (rows.next()) {
                    pins.add(new Pin(rows.getObject("card_id", UUID.class), Phase.fromWire(rows.getString("phase")),
                            rows.getString("role_id"), rows.getInt("version"), rows.getString("source"),
                            rows.getTimestamp("pinned_at").toInstant(),
                            rows.getObject("pinned_by_account", UUID.class)));
                }
                return pins;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read role pins", ex);
        }
    }
}
