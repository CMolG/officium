package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.ports.CardRepository;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * card://JAVA-2666: the cards a pick leaves out, by id and from stored rows, never by a card view. Split from
 * {@link AgentWorkService} so the pick's reads stay countable in one place.
 */
final class WorkingCards {

    private WorkingCards() {
    }

    /**
     * The ids of the cards behind {@code keys}, from one read of the stored rows (no view, no access check). A key that
     * is no card of the project leaves nothing out, and the rest of the list still does; a card the caller may not
     * read is left out of the pick all the same, which is what an exclusion is for.
     */
    static Set<UUID> idsOf(CardRepository rows, UUID projectId, Collection<String> keys) {
        return keys.isEmpty() ? new HashSet<>() : new HashSet<>(rows.idsByKeys(projectId, keys).values());
    }

    /** {@code excludedIds}, the cards an agent is on right now, and the cards held for a person's answer. */
    static Set<UUID> of(List<AgentWorkView> active, Set<UUID> awaiting,
            Set<UUID> excludedIds) {
        Set<UUID> working = new HashSet<>(excludedIds);
        active.forEach(view -> working.add(view.cardId()));
        // Exclude unanswered requests before ranking, including protected paths (JAVA-2159).
        working.addAll(awaiting);
        return working;
    }
}
