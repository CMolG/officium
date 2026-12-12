package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.AccountSubscriptionRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** card://JAVA-1047: the account's subscription price, the one row per account the value report reads. */
@ApplicationScoped
public class JdbcAccountSubscriptionRepository implements AccountSubscriptionRepository {

    private final DataSource dataSource;

    public JdbcAccountSubscriptionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Map<String, Double> monthlyUsdOf(UUID accountId) {
        Map<String, Double> result = new HashMap<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select provider, monthly_usd from officium_account_subscription where account_id = ?")) {
            statement.setObject(1, accountId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("provider"), rs.getDouble("monthly_usd"));
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the subscription prices of " + accountId, ex);
        }
        return result;
    }

    @Override
    public void save(UUID accountId, String provider, double monthlyUsd, Instant updatedAt) {
        String sql = "insert into officium_account_subscription (account_id, provider, monthly_usd, updated_at) "
                + "values (?, ?, ?, ?) on conflict (account_id, provider) do update set "
                + "monthly_usd = excluded.monthly_usd, updated_at = excluded.updated_at";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, accountId);
            statement.setString(2, provider);
            statement.setBigDecimal(3, BigDecimal.valueOf(monthlyUsd));
            statement.setTimestamp(4, Timestamp.from(updatedAt));
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to save the subscription price of " + accountId, ex);
        }
    }
}
