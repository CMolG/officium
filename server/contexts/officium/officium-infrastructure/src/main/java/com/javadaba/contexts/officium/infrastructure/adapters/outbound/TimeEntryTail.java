package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.CardTimeEntry;
import com.javadaba.contexts.officium.domain.TokenUsage;

import java.sql.PreparedStatement;
import java.sql.SQLException;

/** The last parameters of a time entry insert: cache writes, session kind, phase, role, provider and the long-prompt tier. */
final class TimeEntryTail {

    private TimeEntryTail() {
    }

    static void bind(PreparedStatement statement, int from, CardTimeEntry entry) throws SQLException {
        TokenUsage tokens = entry.tokens();
        statement.setLong(from, tokens == null ? 0 : tokens.cacheWrite5mTokens());
        statement.setLong(from + 1, tokens == null ? 0 : tokens.cacheWrite1hTokens());
        statement.setString(from + 2, entry.sessionKind());
        statement.setString(from + 3, entry.phase());
        statement.setString(from + 4, entry.role());
        statement.setString(from + 5, entry.provider());
        UsageColumns.bind(statement, from + 6, tokens);
    }
}
