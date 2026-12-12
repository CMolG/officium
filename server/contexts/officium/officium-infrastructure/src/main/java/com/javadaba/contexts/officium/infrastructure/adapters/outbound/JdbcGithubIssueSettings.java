package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.GithubIssueSettings;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** The per-repository intake switch on Postgres (JAVA-2158); no row means off. */
@ApplicationScoped
public class JdbcGithubIssueSettings implements GithubIssueSettings {

    private final DataSource dataSource;

    public JdbcGithubIssueSettings(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Settings find(String repo) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection
                        .prepareStatement("select enabled, label from officium_github_issue_settings where repo = ?")) {
            statement.setString(1, repo);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? new Settings(rs.getBoolean("enabled"), rs.getString("label")) : Settings.off();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the GitHub intake settings of " + repo, ex);
        }
    }

    @Override
    public java.util.Optional<Permission> issuesPermission(long installationId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("select issues_write, approval_url "
                        + "from officium_github_installation_permission where installation_id = ?")) {
            statement.setLong(1, installationId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next()
                        ? java.util.Optional
                                .of(new Permission(rs.getBoolean("issues_write"), rs.getString("approval_url")))
                        : java.util.Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the Issues permission of installation " + installationId,
                    ex);
        }
    }

    @Override
    public void saveIssuesPermission(long installationId, boolean granted, String approvalUrl) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into officium_github_installation_permission (installation_id, issues_write, approval_url) "
                                + "values (?, ?, ?) on conflict (installation_id) do update set "
                                + "issues_write = excluded.issues_write, approval_url = excluded.approval_url")) {
            statement.setLong(1, installationId);
            statement.setBoolean(2, granted);
            statement.setString(3, approvalUrl);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the Issues permission of installation " + installationId,
                    ex);
        }
    }

    @Override
    public void save(String repo, boolean enabled, String label) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into officium_github_issue_settings (repo, enabled, label) values (?, ?, ?) "
                                + "on conflict (repo) do update set enabled = excluded.enabled, label = excluded.label")) {
            statement.setString(1, repo);
            statement.setBoolean(2, enabled);
            statement.setString(3, label);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the GitHub intake settings of " + repo, ex);
        }
    }
}
