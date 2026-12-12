package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.DocStars.Target;
import com.javadaba.contexts.officium.domain.DocSubscription;
import com.javadaba.contexts.officium.domain.DocSubscription.Reason;
import com.javadaba.contexts.officium.domain.ports.DocSubscriptionRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** JAVA-814: who watches which page or collection, in {@code officium_doc_subscription}. Each row holds an id. */
@ApplicationScoped
public class JdbcDocSubscriptionRepository implements DocSubscriptionRepository {

    private final DataSource dataSource;

    public JdbcDocSubscriptionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<DocSubscription> list(UUID projectId, UUID accountId) {
        String sql = "select page_id, node_id, reason, created_at from officium_doc_subscription "
                + "where project_id = ? and account_id = ? order by created_at, id";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setObject(2, accountId);
            List<DocSubscription> rows = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    rows.add(new DocSubscription(projectId, accountId,
                            new Target(rs.getObject("page_id", UUID.class), rs.getObject("node_id", UUID.class)),
                            Reason.fromWire(rs.getString("reason")), rs.getTimestamp("created_at").toInstant()));
                }
            }
            return rows;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the subscriptions of " + accountId, ex);
        }
    }

    @Override
    public boolean add(DocSubscription subscription) {
        String sql = "insert into officium_doc_subscription (project_id, account_id, page_id, node_id, reason, "
                + "created_at) values (?, ?, ?, ?, ?, ?) on conflict do nothing";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, subscription.projectId());
            statement.setObject(2, subscription.accountId());
            statement.setObject(3, subscription.target().pageId());
            statement.setObject(4, subscription.target().nodeId());
            statement.setString(5, subscription.reason().wire());
            statement.setTimestamp(6, Timestamp.from(subscription.createdAt()));
            return statement.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to subscribe " + subscription.accountId(), ex);
        }
    }

    @Override
    public boolean remove(UUID projectId, UUID accountId, Target target) {
        String column = target.pageId() != null ? "page_id" : "node_id";
        String sql = "delete from officium_doc_subscription where project_id = ? and account_id = ? and " + column
                + " = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setObject(2, accountId);
            statement.setObject(3, target.pageId() != null ? target.pageId() : target.nodeId());
            return statement.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to unsubscribe " + accountId, ex);
        }
    }

    @Override
    public Set<UUID> subscribers(UUID projectId, Target target) {
        String column = target.pageId() != null ? "page_id" : "node_id";
        String sql = "select account_id from officium_doc_subscription where project_id = ? and " + column + " = ?";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, projectId);
            statement.setObject(2, target.pageId() != null ? target.pageId() : target.nodeId());
            Set<UUID> accounts = new HashSet<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    accounts.add(rs.getObject(1, UUID.class));
                }
            }
            return accounts;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to list the subscribers of " + target, ex);
        }
    }

    @Override
    public void forget(UUID projectId, UUID accountId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "delete from officium_doc_subscription where project_id = ? and account_id = ?")) {
            statement.setObject(1, projectId);
            statement.setObject(2, accountId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to erase the subscriptions of " + accountId, ex);
        }
    }
}
