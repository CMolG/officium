package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.HoldoutCheck;
import com.javadaba.contexts.officium.domain.HoldoutVerdict;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Holdout checks and the log of their verdicts (card://JAVA-2156), apart from the card's own rows. */
public interface HoldoutCheckRepository {

    /** The card's checks in position order. */
    List<HoldoutCheck> listByCard(UUID cardId);

    /** Replaces the card's whole set with {@code checks}. */
    void replace(UUID cardId, List<HoldoutCheck> checks);

    void insertVerdicts(List<HoldoutVerdict> verdicts);

    /** The project's verdicts in {@code [from, to)}, oldest first. */
    List<HoldoutVerdict> listVerdictsBetween(UUID projectId, Instant from, Instant to);
}
