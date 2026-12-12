package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import java.util.List;

/** The rollback text predicate keeps key lookup exact, so a project prefix never matches its whole board. */
final class CardSearchText {

    private CardSearchText() {
    }

    static void appendTo(StringBuilder sql, List<Object> params, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        sql.append(" and (lower(key) = lower(?) or number::text = ? or title ilike ?"
                + " or description ilike ? or action_plan ilike ?)");
        params.add(text.strip());
        params.add(text.strip());
        String pattern = "%" + text + "%";
        params.add(pattern);
        params.add(pattern);
        params.add(pattern);
    }
}
