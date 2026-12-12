package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.SpendStop;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpendStopRepository {

    /** {@code false} when the card already holds an open stop (nothing is written). */
    boolean insert(SpendStop stop);

    /** The card's open stop, if any. */
    Optional<SpendStop> openFor(UUID cardId);

    /** Open stops among these cards: one indexed read, which the per-tool beat answers with. */
    List<SpendStop> open(List<UUID> cardIds);

    /** Stores the answer; {@code false} when the stop was answered already. */
    boolean save(SpendStop answered);

    /** The project's stops that began in the period, newest first. */
    List<SpendStop> between(UUID projectId, Instant from, Instant to);
}
