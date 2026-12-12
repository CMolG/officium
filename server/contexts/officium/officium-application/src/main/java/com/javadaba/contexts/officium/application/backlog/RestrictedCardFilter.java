package com.javadaba.contexts.officium.application.backlog;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardVisibility;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.CardRestrictionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** The cards a caller may read: a restricted security card is left out for a viewer (card://JAVA-871). */
@ApplicationScoped
public class RestrictedCardFilter {

    private final CardRestrictionRepository restrictions;

    @Inject
    public RestrictedCardFilter(CardRestrictionRepository restrictions) {
        this.restrictions = restrictions;
    }

    public List<Card> of(Role role, List<Card> cards) {
        var lifts = restrictions.liftedAmong(cards.stream().map(Card::id).toList());
        return cards.stream().filter(card -> {
            var lift = lifts.get(card.id());
            return CardVisibility.readableBy(card, lift == null ? null : lift.liftedAt(), role);
        }).toList();
    }

    /** The keys of the cards among {@code cards} the role cannot read: a projection shows a placeholder for them. */
    public Set<String> hiddenKeys(Role role, List<Card> cards) {
        Set<UUID> readable = of(role, cards).stream().map(Card::id).collect(Collectors.toSet());
        return cards.stream().filter(card -> !readable.contains(card.id())).map(Card::key)
                .collect(Collectors.toSet());
    }
}
