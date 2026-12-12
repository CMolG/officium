package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardSearchCriteria;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.jql.JqlFieldId;
import com.javadaba.contexts.officium.domain.jql.JqlNode;
import com.javadaba.contexts.officium.domain.jql.JqlOp;
import com.javadaba.contexts.officium.domain.jql.JqlTextHint;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.SearchIndexPort;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class JqlCandidates {

    private static final int MAX_TEXT_CANDIDATES = 20_000;

    private JqlCandidates() {
    }

    static List<Card> read(CardRepository cards, SearchIndexPort searchIndex, UUID projectId, Role role,
            JqlNode where) {
        String key = exactKey(where);
        if (key != null) {
            return cards.findByKey(projectId, key).stream().toList();
        }
        String textHint = JqlTextHint.extract(where);
        if (textHint == null || RestrictedCardText.textBlind(role)) {
            return cards.findAllByProject(projectId);
        }
        CardSearchCriteria narrowing = new CardSearchCriteria(textHint, null, null, null, null, null, null, null,
                null, null, null, CardSearchCriteria.Sort.ORDER, null, MAX_TEXT_CANDIDATES);
        return searchIndex.search(projectId, narrowing).items();
    }

    /** Only a required positive key predicate can discard other candidates before evaluation. */
    private static String exactKey(JqlNode where) {
        if (where == null) {
            return null;
        }
        List<JqlNode> required = where instanceof JqlNode.And and ? and.items() : List.of(where);
        for (JqlNode node : required) {
            if (node instanceof JqlNode.Clause clause && clause.field() == JqlFieldId.KEY
                    && (clause.op() == JqlOp.EQ || clause.op() == JqlOp.IN) && clause.values().size() == 1) {
                String key = clause.values().getFirst().raw();
                // Use the evaluator for non-ASCII input, where Unicode case folding can differ.
                if (key.chars().allMatch(c -> c < 128)) {
                    return key.toUpperCase(Locale.ROOT);
                }
            }
        }
        return null;
    }
}
