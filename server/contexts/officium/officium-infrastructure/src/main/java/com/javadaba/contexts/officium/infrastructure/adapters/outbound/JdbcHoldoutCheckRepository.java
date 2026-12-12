package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.HoldoutCheck;
import com.javadaba.contexts.officium.domain.HoldoutVerdict;
import com.javadaba.contexts.officium.domain.ports.HoldoutCheckRepository;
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

/** card://JAVA-2156: {@code officium_holdout_checks} and the append-only {@code officium_holdout_verdicts}. */
@ApplicationScoped
public class JdbcHoldoutCheckRepository implements HoldoutCheckRepository {

    private static final String INSERT_CHECK = "insert into officium_holdout_checks (id, project_id, card_id, label, "
            + "kind, text, position, author, created_at, updated_at) values (?, ?, ?, ?, ?, ?, ?, cast(? as jsonb), ?, ?)";

    private static final String INSERT_VERDICT = "insert into officium_holdout_verdicts (id, project_id, card_id, "
            + "exit_id, exit_kind, check_id, label, verdict, visible_criteria_met, actor, at) "
            + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as jsonb), ?)";

    private final DataSource dataSource;

    public JdbcHoldoutCheckRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<HoldoutCheck> listByCard(UUID cardId) {
        String sql = "select id, project_id, card_id, label, kind, text, position, author, created_at, updated_at "
                + "from officium_holdout_checks where card_id = ? order by position";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, cardId);
            try (ResultSet rows = statement.executeQuery()) {
                List<HoldoutCheck> checks = new ArrayList<>();
                while (rows.next()) {
                    checks.add(new HoldoutCheck(rows.getObject("id", UUID.class),
                            rows.getObject("project_id", UUID.class), rows.getObject("card_id", UUID.class),
                            rows.getString("label"), HoldoutCheck.Kind.fromWire(rows.getString("kind")),
                            rows.getString("text"), rows.getInt("position"),
                            OfficiumJson.readActor(rows.getString("author")),
                            rows.getTimestamp("created_at").toInstant(), rows.getTimestamp("updated_at").toInstant()));
                }
                return checks;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read holdout checks", ex);
        }
    }

    @Override
    public void replace(UUID cardId, List<HoldoutCheck> checks) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement delete = connection
                    .prepareStatement("delete from officium_holdout_checks where card_id = ?");
                    PreparedStatement insert = connection.prepareStatement(INSERT_CHECK)) {
                delete.setObject(1, cardId);
                delete.executeUpdate();
                for (HoldoutCheck check : checks) {
                    insert.setObject(1, check.id());
                    insert.setObject(2, check.projectId());
                    insert.setObject(3, check.cardId());
                    insert.setString(4, check.label());
                    insert.setString(5, check.kind().wire());
                    insert.setString(6, check.text());
                    insert.setInt(7, check.position());
                    insert.setString(8, OfficiumJson.writeActor(check.author()));
                    insert.setTimestamp(9, Timestamp.from(check.createdAt()));
                    insert.setTimestamp(10, Timestamp.from(check.updatedAt()));
                    insert.executeUpdate();
                }
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to write holdout checks", ex);
        }
    }

    @Override
    public void insertVerdicts(List<HoldoutVerdict> verdicts) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(INSERT_VERDICT)) {
            for (HoldoutVerdict verdict : verdicts) {
                statement.setObject(1, verdict.id());
                statement.setObject(2, verdict.projectId());
                statement.setObject(3, verdict.cardId());
                statement.setObject(4, verdict.exitId());
                statement.setString(5, verdict.exitKind().wire());
                statement.setObject(6, verdict.checkId());
                statement.setString(7, verdict.label());
                statement.setString(8, verdict.verdict());
                statement.setObject(9, verdict.visibleCriteriaMet());
                statement.setString(10, OfficiumJson.writeActor(verdict.actor()));
                statement.setTimestamp(11, Timestamp.from(verdict.at()));
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to record holdout verdicts", ex);
        }
    }

    @Override
    public List<HoldoutVerdict> listVerdictsBetween(UUID projectId, Instant from, Instant to) {
        String sql = "select id, project_id, card_id, exit_id, exit_kind, check_id, label, verdict, "
                + "visible_criteria_met, actor, at from officium_holdout_verdicts "
                + "where project_id = ? and at >= ? and at < ? order by at, id";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setTimestamp(2, Timestamp.from(from));
            statement.setTimestamp(3, Timestamp.from(to));
            try (ResultSet rows = statement.executeQuery()) {
                List<HoldoutVerdict> verdicts = new ArrayList<>();
                while (rows.next()) {
                    boolean met = rows.getBoolean("visible_criteria_met");
                    Boolean visible = rows.wasNull() ? null : met;
                    verdicts.add(new HoldoutVerdict(rows.getObject("id", UUID.class),
                            rows.getObject("project_id", UUID.class), rows.getObject("card_id", UUID.class),
                            rows.getObject("exit_id", UUID.class),
                            HoldoutVerdict.ExitKind
                                    .valueOf(rows.getString("exit_kind").toUpperCase(java.util.Locale.ROOT)),
                            rows.getObject("check_id", UUID.class), rows.getString("label"),
                            rows.getString("verdict"), visible, OfficiumJson.readActor(rows.getString("actor")),
                            rows.getTimestamp("at").toInstant()));
                }
                return verdicts;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read holdout verdicts", ex);
        }
    }
}
