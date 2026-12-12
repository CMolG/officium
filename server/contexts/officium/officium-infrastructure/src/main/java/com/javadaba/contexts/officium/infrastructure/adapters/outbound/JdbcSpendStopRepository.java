package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.contexts.officium.domain.SpendStop;
import com.javadaba.contexts.officium.domain.ports.SpendStopRepository;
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
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class JdbcSpendStopRepository implements SpendStopRepository {

    private static final String SELECT = "select id, project_id, card_id, spent, cap, unit, session_ref, machine, "
            + "stopped_at, answer, answered_at, new_cap from officium_card_spend_stop";

    private final DataSource dataSource;

    public JdbcSpendStopRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean insert(SpendStop stop) {
        return update("insert into officium_card_spend_stop (id, project_id, card_id, spent, cap, unit, session_ref, "
                + "machine, stopped_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?) on conflict (card_id) where answer is null "
                + "do nothing", stop.id(), stop.projectId(), stop.cardId(), stop.spent(), stop.cap(),
                stop.unit().wire(), stop.sessionRef(), stop.machine(), Timestamp.from(stop.stoppedAt()));
    }

    @Override
    public Optional<SpendStop> openFor(UUID cardId) {
        List<SpendStop> found = query(SELECT + " where card_id = ? and answer is null", cardId);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    @Override
    public List<SpendStop> open(List<UUID> cardIds) {
        if (cardIds.isEmpty()) {
            return List.of();
        }
        return query(SELECT + " where answer is null and card_id = any (?)", (Object) cardIds.toArray(UUID[]::new));
    }

    @Override
    public boolean save(SpendStop answered) {
        return update("update officium_card_spend_stop set answer = ?, answered_at = ?, new_cap = ? "
                + "where id = ? and answer is null", answered.answer().wire(), Timestamp.from(answered.answeredAt()),
                answered.newCap(), answered.id());
    }

    @Override
    public List<SpendStop> between(UUID projectId, Instant from, Instant to) {
        return query(SELECT + " where project_id = ? and stopped_at >= ? and stopped_at < ? "
                + "order by stopped_at desc", projectId, Timestamp.from(from), Timestamp.from(to));
    }

    private boolean update(String sql, Object... params) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(connection, statement, params);
            return statement.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to write a spend stop", ex);
        }
    }

    private List<SpendStop> query(String sql, Object... params) {
        List<SpendStop> result = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(connection, statement, params);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(read(rs));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read spend stops", ex);
        }
        return result;
    }

    private static void bind(Connection connection, PreparedStatement statement, Object[] params)
            throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            if (value instanceof UUID[] ids) {
                statement.setArray(i + 1, connection.createArrayOf("uuid", ids));
            } else {
                statement.setObject(i + 1, value);
            }
        }
    }

    private static SpendStop read(ResultSet rs) throws SQLException {
        String answer = rs.getString("answer");
        Timestamp answeredAt = rs.getTimestamp("answered_at");
        double newCap = rs.getDouble("new_cap");
        Double raised = rs.wasNull() ? null : newCap;
        return new SpendStop(rs.getObject("id", UUID.class), rs.getObject("project_id", UUID.class),
                rs.getObject("card_id", UUID.class), rs.getDouble("spent"), rs.getDouble("cap"),
                SpendCapSettings.Unit.fromWire(rs.getString("unit")), rs.getString("session_ref"),
                rs.getString("machine"), rs.getTimestamp("stopped_at").toInstant(),
                answer == null ? null : SpendStop.Answer.fromWire(answer),
                answeredAt == null ? null : answeredAt.toInstant(), raised);
    }
}
