package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.LongPrompt;
import com.javadaba.contexts.officium.domain.TokenUsage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** The token columns both usage tables share: the whole usage and its long-prompt part (card://JAVA-1844). */
final class UsageColumns {

    static final String NAMES = "long_tokens_in, long_cached_tokens_in, long_tokens_out, long_cache_write_5m_tokens, "
            + "long_cache_write_1h_tokens, service_tier, long_prompt_above";

    /** The same five, summed and aliased, for a grouped read of a table aliased {@code e}. */
    static final String SUMS = "sum(e.long_tokens_in) as long_tokens_in, sum(e.long_cached_tokens_in) as long_cached_tokens_in, "
            + "sum(e.long_tokens_out) as long_tokens_out, sum(e.long_cache_write_5m_tokens) as long_cache_write_5m_tokens, "
            + "sum(e.long_cache_write_1h_tokens) as long_cache_write_1h_tokens, "
            + "cast(null as text) as service_tier, cast(null as bigint) as long_prompt_above";

    private UsageColumns() {
    }

    /** Binds the long part, the service tier and the threshold to the parameters from {@code first} on (seven). */
    static void bind(PreparedStatement statement, int first, TokenUsage tokens) throws SQLException {
        LongPrompt part = tokens == null ? LongPrompt.ZERO : tokens.longPrompt();
        statement.setLong(first, part.tokensIn());
        statement.setLong(first + 1, part.cachedTokensIn());
        statement.setLong(first + 2, part.tokensOut());
        statement.setLong(first + 3, part.cacheWrite5mTokens());
        statement.setLong(first + 4, part.cacheWrite1hTokens());
        statement.setString(first + 5, tokens == null ? null : tokens.serviceTier());
        statement.setObject(first + 6, tokens == null ? null : tokens.longPromptAbove());
    }

    static TokenUsage usage(ResultSet rs) throws SQLException {
        return new TokenUsage(rs.getLong("tokens_in"), rs.getLong("cached_tokens_in"), rs.getLong("reasoning_tokens"),
                rs.getLong("tokens_out"), rs.getLong("cache_write_5m_tokens"), rs.getLong("cache_write_1h_tokens"),
                read(rs), rs.getString("service_tier"), (Long) rs.getObject("long_prompt_above"));
    }

    static LongPrompt read(ResultSet rs) throws SQLException {
        return new LongPrompt(rs.getLong("long_tokens_in"), rs.getLong("long_cached_tokens_in"),
                rs.getLong("long_tokens_out"), rs.getLong("long_cache_write_5m_tokens"),
                rs.getLong("long_cache_write_1h_tokens"));
    }
}
