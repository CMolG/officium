package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.SessionKindRepository;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

@ApplicationScoped
public class JdbcSessionKindRepository implements SessionKindRepository {

    private static final List<String> TABLES = List.of("officium_card_time_entry", "officium_session_overhead");

    private final DataSource dataSource;

    public JdbcSessionKindRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void mark(String sessionRef, String kind) {
        try (Connection connection = dataSource.getConnection()) {
            for (String table : TABLES) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "update " + table + " set session_kind = ? where session_ref = ?")) {
                    statement.setString(1, kind);
                    statement.setString(2, sessionRef);
                    statement.executeUpdate();
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Unable to mark the kind of session " + sessionRef, ex);
        }
    }
}
