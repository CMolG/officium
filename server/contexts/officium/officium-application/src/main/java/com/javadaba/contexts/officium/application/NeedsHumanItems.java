package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.javadaba.contexts.officium.application.CardRequestService.CardRequestView;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JAVA-1133: what {@code cards.needsHuman} answers over MCP and REST: the human cards, then the AI cards an
 * agent waits on a person for through an OPEN request (the board's Needs you lane shows both). One merge for
 * both doors. A done, declined or closed request waits on its agent, not on a person, so it is not listed.
 */
public final class NeedsHumanItems {

    private NeedsHumanItems() {
    }

    /** The request an item carries inline: a subset of {@link CardRequestView}; an open one has no answer yet. */
    public record OpenRequest(UUID id, String action, String detail, String why, String kind, Instant createdAt,
            ActorJson createdBy) {

        static OpenRequest of(CardRequestView view) {
            return new OpenRequest(view.id(), view.action(), view.detail(), view.why(), view.kind(),
                    view.createdAt(), view.createdBy());
        }
    }

    /** One item: the card's own fields, whether a person's wall has a form, and its open request (or null). */
    public record NeedsHumanItem(@JsonUnwrapped CardView card, boolean hasForm, OpenRequest request) {
    }

    /**
     * Human cards first, in card order; then the cards holding an open request, oldest request first. A human
     * card holding a request carries it and is never listed twice. {@code assignee=me} filters only the human
     * cards: a request is addressed to no one, as the board lane shows it to every member.
     */
    public static List<NeedsHumanItem> list(CardService cards, CardFormService cardForms,
            CardRequestService requests, UUID accountId, UUID projectId, String assignee) {
        Map<UUID, CardRequestView> open = new HashMap<>();
        List<CardRequestView> ordered = new ArrayList<>();
        for (CardRequestView request : requests.live(accountId, projectId)) {
            if ("open".equals(request.status())) {
                ordered.add(request);
                open.putIfAbsent(request.cardId(), request);
            }
        }
        List<NeedsHumanItem> items = new ArrayList<>();
        List<UUID> seen = new ArrayList<>();
        for (CardView card : cards.needsHuman(accountId, projectId, assignee)) {
            seen.add(card.id());
            CardRequestView request = open.get(card.id());
            items.add(new NeedsHumanItem(card,
                    cardForms.find(accountId, projectId, card.id().toString()).isPresent(),
                    request == null ? null : OpenRequest.of(request)));
        }
        for (CardRequestView request : ordered) {
            if (open.get(request.cardId()) == request && !seen.contains(request.cardId())) {
                items.add(new NeedsHumanItem(cards.get(accountId, projectId, request.cardId().toString()), false,
                        OpenRequest.of(request)));
            }
        }
        return items;
    }
}
