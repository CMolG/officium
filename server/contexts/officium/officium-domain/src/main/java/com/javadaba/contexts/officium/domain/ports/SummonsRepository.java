package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Summons;
import com.javadaba.contexts.officium.domain.SummonsItem;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The summons rounds (JAVA-1145), and the set of things a person is pending on. */
public interface SummonsRepository {

    /** Open requests on AI cards, and unanswered forms of human cards that block a card an agent will work. */
    List<SummonsItem> pending(UUID projectId, UUID accountId);

    Optional<Summons> findOpen(UUID accountId, UUID projectId);

    Optional<Summons> find(UUID summonsId);

    List<Summons> openFor(UUID accountId);

    /**
     * Inserts, or overwrites the whole row: for the writes that overwrite the person's fields on purpose (a new
     * round, a close). A write on behalf of one actor touches only that actor's columns, as {@link #asked} does.
     */
    void save(Summons summons);

    /** Records that an agent asked again: touches only {@code asked_at} of a still-open round (JAVA-1573). */
    void asked(UUID summonsId, Instant at);

    /** Inserts a first round unless the account already has one open for the project; false when it lost the race. */
    boolean openFirst(Summons summons);
}
