package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.DocAnswerLedger;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** JAVA-812: the answers given, in {@code officium_doc_answer}: every ask and how it ended (answered, no_source, no_answer, failed, refused), the cited pages, the model, the cost and the vote. The question only as a hash. */
@ApplicationScoped
public class JdbcDocAnswerLedger implements DocAnswerLedger {

    private final DataSource dataSource;

    public JdbcDocAnswerLedger(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public int answeredSince(UUID projectId, Instant since) {
        String sql = "select count(*) from officium_doc_answer where project_id = ? and outcome = 'answered' "
                + "and created_at >= ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setTimestamp(2, Timestamp.from(since));
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to count the AI answers of " + projectId, ex);
        }
    }

    @Override
    public void record(Entry entry) {
        String sql = "insert into officium_doc_answer (id, project_id, account_id, created_at, outcome, "
                + "question_hash, cited_paths, model, sources, latency_ms, tokens_in, tokens_out, cost_usd) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, entry.id());
            statement.setObject(2, entry.projectId());
            statement.setObject(3, entry.accountId());
            statement.setTimestamp(4, Timestamp.from(entry.at()));
            statement.setString(5, entry.outcome());
            statement.setString(6, entry.questionHash());
            statement.setString(7, String.join("\n", entry.cited()));
            statement.setString(8, entry.model());
            statement.setInt(9, entry.sources());
            statement.setLong(10, entry.latencyMs());
            statement.setInt(11, entry.tokensIn());
            statement.setInt(12, entry.tokensOut());
            statement.setDouble(13, entry.costUsd());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to record an AI answer of " + entry.accountId(), ex);
        }
        Log.infof("officium:docs_answer outcome=%s sources=%d latencyMs=%d tokensIn=%d tokensOut=%d costUsd=%.5f",
                entry.outcome(), entry.sources(), entry.latencyMs(), entry.tokensIn(), entry.tokensOut(),
                entry.costUsd());
    }

    @Override
    public boolean vote(UUID projectId, UUID accountId, UUID answerId, boolean helpful) {
        String sql = "update officium_doc_answer set helpful = ? where id = ? and project_id = ? and account_id = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, helpful);
            statement.setObject(2, answerId);
            statement.setObject(3, projectId);
            statement.setObject(4, accountId);
            return statement.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to vote on the AI answer " + answerId, ex);
        }
    }
}
