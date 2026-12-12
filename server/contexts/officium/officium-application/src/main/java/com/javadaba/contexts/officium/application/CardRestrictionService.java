package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardVisibility;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.CardRestrictionRepository;
import com.javadaba.contexts.officium.domain.ports.CardRestrictionRepository.Lift;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * The project owner's switch on a security card's restriction (card://JAVA-871): lift it before the card is done, or
 * put it back. Only the owner may, and only a security card has one. Setting what already holds changes nothing.
 */
@ApplicationScoped
public class CardRestrictionService {

    /** The card after the switch: its key and how it now reads for the owner. */
    public record RestrictionView(String key, boolean restricted, CardVisibilityView visibility) {
    }

    private final CardService cardService;
    private final CardRepository cards;
    private final CardRestrictionRepository restrictions;
    private final ProjectAccessGuard guard;
    private final ActivityPublisher activity;
    private final Clock clock;

    @Inject
    public CardRestrictionService(CardService cardService, CardRepository cards,
            CardRestrictionRepository restrictions, ProjectAccessGuard guard, ActivityPublisher activity) {
        this(cardService, cards, restrictions, guard, activity, Clock.systemUTC());
    }

    CardRestrictionService(CardService cardService, CardRepository cards, CardRestrictionRepository restrictions,
            ProjectAccessGuard guard, ActivityPublisher activity, Clock clock) {
        this.cardService = cardService;
        this.cards = cards;
        this.restrictions = restrictions;
        this.guard = guard;
        this.activity = activity;
        this.clock = clock;
    }

    public RestrictionView set(UUID accountId, UUID projectId, String keyOrId, boolean restricted, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        UUID cardId = cardService.resolveCardId(accountId, projectId, keyOrId);
        Card card = cards.findById(projectId, cardId)
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No such card"));
        if (card.category() != Category.SECURITY) {
            throw OfficiumException.badRequest("not_restrictable", "Only a security card can be restricted");
        }
        Lift before = restrictions.liftedAmong(java.util.List.of(cardId)).get(cardId);
        if (restricted && before != null) {
            restrictions.restore(cardId);
            record(card, actor, "restriction.restored", "Restricted the card again until it is completed");
            before = null;
        } else if (!restricted && before == null && CardVisibility.restricted(card, null)) {
            before = new Lift(cardId, accountId, Instant.now(clock));
            restrictions.lift(before);
            record(card, actor, "restriction.lifted", "Lifted the restriction before the card is completed");
        }
        Instant liftedAt = before == null ? null : before.liftedAt();
        boolean now = CardVisibility.restricted(card, liftedAt);
        return new RestrictionView(card.key(), now, CardVisibilityView.of(
                CardVisibility.levelFor(card, liftedAt, Role.OWNER), before));
    }

    private void record(Card card, Actor actor, String operation, String summary) {
        activity.record(card.projectId(), card.id(), card.key(), actor, operation, summary, Instant.now(clock));
    }
}
