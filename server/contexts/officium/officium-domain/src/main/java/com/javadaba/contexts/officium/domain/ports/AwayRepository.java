package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Away;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Whether an account is away and the one summary it owes on return (JAVA-2394). One row per account. */
public interface AwayRepository {

    Optional<Away> find(UUID accountId);

    /** Starts a period, replacing a previous one together with its unseen summary. */
    void start(UUID accountId, LocalDate until, Instant since);

    /** Ends the period now. Nothing happens when there is none or it already ended. */
    void end(UUID accountId, Instant at);

    /** Claims this period's summary once, provided the period has not been replaced. */
    boolean markSeen(UUID accountId, Away period, Instant at);
}
