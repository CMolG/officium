package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.CardSearchCriteria;

import java.util.List;
import java.util.function.BooleanSupplier;
import javax.sql.DataSource;

/**
 * The {@code order by} of {@link JdbcCardRepository}'s card search, by the criteria's sort. Relevance with a query
 * orders by the title's trigram similarity to it (card://JAVA-2624, the rollback path's ranking) and adds the query to
 * {@code params}, ahead of the limit and offset. Migration 003 creates {@code pg_trgm} with {@code failOnError:
 * false}, so {@link TrigramExtension} is asked, only when a text is ranked: without the extension the same sort ranks
 * a title match, then a description match, then the rest, with the {@code ilike} the filter uses, instead of failing
 * the search on a missing {@code similarity()}. Relevance without a query is the board order.
 */
final class CardSearchOrder {

    private CardSearchOrder() {
    }

    /** The whole {@code order by} fragment of a search on {@code dataSource}, leading space included. */
    static String orderBy(CardSearchCriteria criteria, List<Object> params, DataSource dataSource) {
        return " order by " + clause(criteria, params, () -> TrigramExtension.isIn(dataSource));
    }

    static String clause(CardSearchCriteria criteria, List<Object> params, BooleanSupplier trigramAvailable) {
        return switch (criteria.sort()) {
            case ORDER -> "card_order asc, id asc";
            case PRIORITY -> JdbcCardRepository.PRIORITY_RANK_CASE + " asc, id asc";
            case UPDATED -> "updated_at desc, id asc";
            case CREATED -> "created_at desc, id asc";
            case RELEVANCE -> relevance(criteria.text(), params, trigramAvailable);
        };
    }

    private static String relevance(String text, List<Object> params, BooleanSupplier trigramAvailable) {
        if (text == null || text.isBlank()) {
            return "card_order asc, id asc";
        }
        if (trigramAvailable.getAsBoolean()) {
            params.add(text.strip());
            return "similarity(title, ?) desc, updated_at desc, id asc";
        }
        String pattern = "%" + text + "%";
        params.add(pattern);
        params.add(pattern);
        return "(case when title ilike ? then 0 when description ilike ? then 1 else 2 end) asc,"
                + " updated_at desc, id asc";
    }
}
