package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.github.GithubIssueLink;
import com.javadaba.contexts.officium.domain.ports.GithubIssueLinks;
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

/** The GitHub issue links on Postgres (JAVA-2158); every lookup is by a primary key or an index. */
@ApplicationScoped
public class JdbcGithubIssueLinks implements GithubIssueLinks {

    private static final String SELECT = "select issue_id, repo, installation_id, issue_number, project_id, card_id, "
            + "card_key, wanted_state, posted_state, created_at from officium_github_issue_link";

    private final DataSource dataSource;

    public JdbcGithubIssueLinks(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean create(GithubIssueLink link) {
        return update("insert into officium_github_issue_link (issue_id, repo, installation_id, issue_number, "
                + "project_id, card_id, card_key, wanted_state, posted_state, created_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) on conflict (issue_id) do nothing", statement -> {
                    statement.setLong(1, link.issueId());
                    statement.setString(2, link.repo());
                    statement.setLong(3, link.installationId());
                    statement.setInt(4, link.number());
                    statement.setObject(5, link.projectId());
                    statement.setObject(6, link.cardId());
                    statement.setString(7, link.cardKey());
                    statement.setString(8, link.wantedState());
                    statement.setString(9, link.postedState());
                    statement.setTimestamp(10, Timestamp.from(link.createdAt()));
                }) == 1;
    }

    @Override
    public Optional<GithubIssueLink> byIssue(long issueId) {
        return read(SELECT + " where issue_id = ?", statement -> statement.setLong(1, issueId)).stream().findFirst();
    }

    @Override
    public Optional<GithubIssueLink> byCard(UUID cardId) {
        return read(SELECT + " where card_id = ?", statement -> statement.setObject(1, cardId)).stream().findFirst();
    }

    @Override
    public int createdSince(String repo, Instant since) {
        return read(SELECT + " where repo = ? and created_at >= ?", statement -> {
            statement.setString(1, repo);
            statement.setTimestamp(2, Timestamp.from(since));
        }).size();
    }

    @Override
    public void want(UUID cardId, String state) {
        update("update officium_github_issue_link set wanted_state = ? where card_id = ?", statement -> {
            statement.setString(1, state);
            statement.setObject(2, cardId);
        });
    }

    @Override
    public List<GithubIssueLink> due(int limit) {
        return read(SELECT + " where posted_state is distinct from wanted_state order by created_at limit ?",
                statement -> statement.setInt(1, limit));
    }

    @Override
    public List<GithubIssueLink> open(int limit) {
        return read(SELECT + " where wanted_state not like 'completed%' and wanted_state not like 'rejected%' "
                + "order by created_at limit ?", statement -> statement.setInt(1, limit));
    }

    @Override
    public void posted(long issueId, String state) {
        update("update officium_github_issue_link set posted_state = ? where issue_id = ?", statement -> {
            statement.setString(1, state);
            statement.setLong(2, issueId);
        });
    }

    private interface Binder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    private int update(String sql, Binder binder) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            return statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to write a GitHub issue link", ex);
        }
    }

    private List<GithubIssueLink> read(String sql, Binder binder) {
        List<GithubIssueLink> found = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    found.add(new GithubIssueLink(rs.getLong("issue_id"), rs.getString("repo"),
                            rs.getLong("installation_id"), rs.getInt("issue_number"),
                            rs.getObject("project_id", UUID.class), rs.getObject("card_id", UUID.class),
                            rs.getString("card_key"), rs.getString("wanted_state"), rs.getString("posted_state"),
                            rs.getTimestamp("created_at").toInstant()));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read GitHub issue links", ex);
        }
        return found;
    }
}
