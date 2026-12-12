package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.CardVisibility;
import com.javadaba.contexts.officium.domain.ports.CardRestrictionRepository;

import java.time.Instant;
import java.util.UUID;

/**
 * How a card reads for the caller (card://JAVA-871): {@code level} is {@code open}, {@code restricted} (the caller
 * reads a restricted card) or {@code redacted} (the caller sees the placeholder). {@code liftedBy} and
 * {@code liftedAt} are set when the project owner lifted the restriction on this one card, null otherwise.
 */
public record CardVisibilityView(String level, UUID liftedBy, Instant liftedAt) {

    public static final CardVisibilityView OPEN = new CardVisibilityView(CardVisibility.Level.OPEN.wire(), null, null);

    static CardVisibilityView of(CardVisibility.Level level, CardRestrictionRepository.Lift lift) {
        return new CardVisibilityView(level.wire(), lift == null ? null : lift.liftedBy(),
                lift == null ? null : lift.liftedAt());
    }
}
