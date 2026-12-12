package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * {@link CardService#get} for many cards at once: one access check and one assembler pass, the way a list is built
 * (card://JAVA-2595: the request list read each of its cards with its own {@code get} and took seconds in production).
 * Each view is the one this account may see ({@link CardViewAssembler#seenBy}); a missing or deleted id is left
 * out, never an error.
 */
@ApplicationScoped
public class CardBatchReads {

    private final CardRepository cards;
    private final ProjectAccessGuard guard;
    private final CardViewAssembler views;

    public CardBatchReads(CardRepository cards, ProjectAccessGuard guard, CardViewAssembler views) {
        this.cards = cards;
        this.guard = guard;
        this.views = views;
    }

    public List<CardView> getAll(UUID accountId, UUID projectId, Collection<UUID> ids) {
        Role role = guard.requireAccess(projectId, accountId).role();
        if (ids.isEmpty()) {
            return List.of();
        }
        Set<UUID> wanted = Set.copyOf(ids);
        List<Card> found = cards.findAllByProject(projectId).stream()
                .filter(card -> !card.deleted() && wanted.contains(card.id()))
                .toList();
        return views.views(projectId, found).stream().map(view -> views.seenBy(role, view)).toList();
    }
}
