package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardRejection;
import com.javadaba.contexts.officium.domain.CardRoles;
import com.javadaba.contexts.officium.domain.CardWorkflow;
import com.javadaba.contexts.officium.domain.ModRules;
import com.javadaba.contexts.officium.domain.RoleMatrix;
import com.javadaba.contexts.officium.domain.PrecedenceRule;
import com.javadaba.contexts.officium.domain.PrecedenceRules;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Two pieces of {@link CardView}'s construction that read the card alone, kept out of it to hold its size. */
final class CardViewParts {

    private static final Logger LOG = Logger.getLogger(CardViewParts.class.getName());

    private CardViewParts() {
    }

    static Map<String, List<String>> modsOf(Card card, CardWorkflow workflow, RoleMatrix matrix,
            ModRules modRules) {
        return CardRoles.mods(matrix, modRules, card.category(), card.subtype(), card.status(), card.signals(),
                workflow,
                warning -> LOG.log(Level.WARNING, "{0} (card {1})", new Object[]{warning, card.key()}));
    }

    static CardView.RejectionView rejection(CardRejection rejection, String namedCardKey) {
        return rejection == null
                ? null
                : new CardView.RejectionView(rejection.reason().wire(), rejection.reason().label(),
                        rejection.note(), namedCardKey);
    }

    /** The rule that ranks {@code card} and the card's place under it; null when no rule matches it (ADR 0032). */
    static CardView.PrecedenceMark mark(Card card, CardPrecedence.Ranking ranking) {
        int position = PrecedenceRules.rankOf(card, ranking.resolved());
        if (position == 0) {
            return null;
        }
        PrecedenceRule rule = ranking.rules().get(position - 1);
        return new CardView.PrecedenceMark(rule.id(), rule.name(), rule.reason(), position, ranking.rules().size());
    }
}
