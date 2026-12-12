package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.Provider;
import com.javadaba.contexts.officium.domain.ProviderCatalog;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** The provider catalog (card://JAVA-2227), {@code officium_provider}: a row is a provider, in display order. */
@ApplicationScoped
public class JdbcProviderCatalog implements ProviderCatalog {

    private static final String SELECT = "select id, label, efforts from officium_provider order by position, id";

    private final DataSource dataSource;

    public JdbcProviderCatalog(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<Provider> all() {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(SELECT)) {
            List<Provider> providers = new ArrayList<>();
            while (rows.next()) {
                Object[] efforts = (Object[]) rows.getArray("efforts").getArray();
                providers.add(new Provider(rows.getString("id"), rows.getString("label"),
                        java.util.Arrays.stream(efforts).map(String::valueOf).toList()));
            }
            return providers;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to read the providers", ex);
        }
    }
}
