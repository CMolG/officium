package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardRoles;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.RolePinRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * The role version a card is worked under (card://JAVA-405, ADR 0018 decision 2): the pin is taken at the first
 * {@code roles.get} that names the card, per (card, phase, role), because the server cannot know the role the agent
 * picks from {@code eligibleRoles} any earlier. A role the card is not eligible for in its phase is served, never pinned.
 */
@ApplicationScoped
public class RolePinner {

    /** What a {@code roles.get} for a card knows: {@code pinned} is the version already taken, {@code pinnable} whether one may be. */
    public record Scope(UUID cardId, Phase phase, String roleId, Integer pinned, boolean pinnable) {
    }

    private final CardRepository cards;
    private final RolePinRepository pins;
    private final RoleMatrixService roleMatrices;
    private final Clock clock;

    @Inject
    public RolePinner(CardRepository cards, RolePinRepository pins, RoleMatrixService roleMatrices) {
        this(cards, pins, roleMatrices, Clock.systemUTC());
    }

    RolePinner(CardRepository cards, RolePinRepository pins, RoleMatrixService roleMatrices, Clock clock) {
        this.cards = cards;
        this.pins = pins;
        this.roleMatrices = roleMatrices;
        this.clock = clock;
    }

    /** The card must belong to {@code projectId}; its phase comes from its status, and a done card has none. */
    public Scope scope(UUID projectId, UUID cardId, String roleId) {
        Card card = cards.findById(projectId, cardId).filter(found -> !found.deleted())
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No such card"));
        Phase phase = Phase.of(card.status()).orElse(null);
        if (phase == null) {
            return new Scope(cardId, null, roleId, null, false);
        }
        boolean eligible = CardRoles.eligible(roleMatrices.effective(projectId), card.category(), card.subtype(),
                card.status(), card.signals(), card.workflow()).contains(roleId);
        Integer pinned = pins.find(cardId, phase, roleId).map(RolePinRepository.Pin::version).orElse(null);
        return new Scope(cardId, phase, roleId, pinned, eligible);
    }

    /** Stores the pin; if another read pinned first, theirs stands and its version is returned. */
    public int pin(Scope scope, int version, String source, UUID accountId) {
        return pins.insertIfAbsent(new RolePinRepository.Pin(scope.cardId(), scope.phase(), scope.roleId(), version,
                source, Instant.now(clock), accountId)).version();
    }
}
