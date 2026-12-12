package com.javadaba.contexts.officium.domain.ports;

import java.time.Instant;

/**
 * The last usage report each session's harness sent (card://JAVA-2603). A report carries the session's cumulative
 * totals and a sequence number that only grows; the ledger keeps the highest one, so a slow mid-run report or a retry
 * that lands after the final report can never overwrite it.
 */
public interface UsageReportLedger {

    /**
     * Records {@code seq} for the session when it is higher than the one recorded, first wins on a tie. True when the
     * report is the newest and may be applied; false when a report of the same or a higher number is already in.
     * {@code unknownTracks}: how many of its tracks carry model calls whose usage the transcript did not record, so
     * the session stays pending until a later, complete report reconciles it.
     */
    boolean advance(String sessionRef, long seq, int unknownTracks, Instant at);

    /** How many sessions reported since {@code since} still carry tracks of unknown usage. */
    int pendingSince(Instant since);
}
