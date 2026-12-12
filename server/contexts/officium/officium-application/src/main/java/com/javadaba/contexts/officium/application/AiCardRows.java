package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardRules;
import com.javadaba.contexts.officium.domain.RunState;
import com.javadaba.contexts.officium.domain.CardSearchCriteria;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardRepository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * card://JAVA-2666: what {@link AgentWorkService} reads of a card to decide whether it is anyone's to work, from the
 * stored row. A full {@link CardView} (links, comments, matrix) per card was most of a machine-bound next-run's 3 s
 * on a board of 44 In-progress epics; the view is built only for the card the answer names.
 */
final class AiCardRows {

    /** A board, not a backlog. */
    private static final int LIMIT = 200;

    private AiCardRows() {
    }

    static void requireWorkable(EpicSweeps sweeps, UUID projectId, CardView card) {
        if (sweeps == null || !Category.EPIC.wire().equals(card.category()) || !sweeps.epicMode(projectId)) {
            CardRules.requireWorkable(
                    card.category() == null ? null : Category.fromWire(card.category()),
                    RunState.RUNNING);
        }
    }

    /**
     * The In-progress agent cards nobody works now, in board order. Outside epic mode an epic is never a unit, so it
     * is dropped here, before any run is looked up for it.
     */
    static List<Card> unworked(CardRepository cards, UUID projectId, Set<UUID> working, boolean epicMode) {
        CardSearchCriteria criteria = new CardSearchCriteria(null, Status.DOING, null, null, null, null, Executor.AI,
                null, null, null, null, CardSearchCriteria.Sort.ORDER, null, LIMIT);
        return cards.search(projectId, criteria).items().stream().filter(card -> !card.deleted())
                .filter(card -> !working.contains(card.id()))
                .filter(card -> epicMode || card.category() != Category.EPIC).toList();
    }

    /** The card a person's answer returns to an agent: open and an agent's, which a closed or human card is not. */
    static Optional<Card> resumable(CardRepository cards, UUID projectId, UUID cardId) {
        return cards.findById(projectId, cardId).filter(card -> !card.deleted())
                .filter(card -> !card.status().closed() && card.executor() == Executor.AI);
    }
}
