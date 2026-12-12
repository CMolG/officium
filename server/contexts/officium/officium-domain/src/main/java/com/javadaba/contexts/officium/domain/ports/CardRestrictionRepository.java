package com.javadaba.contexts.officium.domain.ports;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * The security cards whose owner lifted the restriction (card://JAVA-871). A card with no row is restricted, so
 * every security card is born restricted with no backfill.
 */
public interface CardRestrictionRepository {

    /** A lift: who and when. */
    record Lift(UUID cardId, UUID liftedBy, Instant liftedAt) {
    }

    /** The lifts among the given cards, by card, in one read: a list view costs one query. */
    Map<UUID, Lift> liftedAmong(Collection<UUID> cardIds);

    void lift(Lift lift);

    /** Puts the restriction back. */
    void restore(UUID cardId);
}
