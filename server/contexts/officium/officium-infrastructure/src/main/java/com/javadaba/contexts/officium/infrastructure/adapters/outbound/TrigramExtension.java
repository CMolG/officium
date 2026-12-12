package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;

/**
 * Whether {@code pg_trgm} is installed in the database behind a {@link DataSource}. Migration 003 creates it with
 * {@code failOnError: false} (it may need a superuser), so {@code similarity()} is a dependency to check, never to
 * assume (card://JAVA-2624). Only a positive answer is kept: an extension created later is picked up by the next
 * search, and a missing one costs one catalog lookup per ranked search.
 */
final class TrigramExtension {

    private static final String PRESENT = "select exists (select 1 from pg_extension where extname = 'pg_trgm')";

    private static final Map<DataSource, Boolean> INSTALLED = new ConcurrentHashMap<>();

    private TrigramExtension() {
    }

    static boolean isIn(DataSource dataSource) {
        if (INSTALLED.containsKey(dataSource)) {
            return true;
        }
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(PRESENT);
                ResultSet rs = statement.executeQuery()) {
            boolean present = rs.next() && rs.getBoolean(1);
            if (present) {
                INSTALLED.put(dataSource, Boolean.TRUE);
            }
            return present;
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to check whether pg_trgm is installed", ex);
        }
    }
}
