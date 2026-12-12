package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.CardVisibility;

import java.util.List;
import java.util.Map;

/**
 * The placeholder a caller who cannot read a restricted security card sees (card://JAVA-871). It is an ALLOWLIST: the
 * view is built only from the structural fields below, so a text field added to {@link CardView} later is empty here
 * until someone decides it is safe.
 */
final class CardRedaction {

    private CardRedaction() {
    }

    static CardView redact(CardView card, CardVisibilityView visibility) {
        return new CardView(card.id(), card.projectId(), card.key(), card.number(), CardVisibility.PLACEHOLDER_TITLE,
                "", "", "", card.status(), card.runState(), card.priority(), card.executor(), card.category(),
                card.order(), card.estimate(), card.epic(), List.of(), List.of(), card.related(), card.blocks(),
                card.blockedBy(), card.relatedBy(), card.blocked(), card.version(), card.createdAt(),
                card.updatedAt(), null, null, null, null, null, false, card.sprintId(), card.rank(), List.of(), null,
                card.eligibleRoles(), card.phase(), null, null, null, Map.of(), Map.of(), 0, null, List.of(), null,
                null, List.of(), false, List.of(), card.workflow(), List.of(), null, null, null, null, null,
                visibility, null);
    }
}
