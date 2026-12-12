package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One reviewer's verdict on one holdout check at one exit from review (card://JAVA-2156). Append-only: what the metrics
 * read to tell a check that failed from one nobody could verify. {@code visibleCriteriaMet} is the send-back's
 * statement about the visible acceptance criteria; it is null on an approval.
 */
public record HoldoutVerdict(UUID id, UUID projectId, UUID cardId, UUID exitId, ExitKind exitKind, UUID checkId,
        String label, String verdict, Boolean visibleCriteriaMet, Actor actor, Instant at) {

    /** How the card left review. */
    public enum ExitKind {
        APPROVAL, SEND_BACK;

        public String wire() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
