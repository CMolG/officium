package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A machine's hold on a unit of work (card://JAVA-2188): the head of the unit (its epic in epic mode, else the card)
 * is the key, and the hold lapses at {@code expiresAt} unless the machine's heartbeat renews it.
 */
public record UnitLease(UUID projectId, String unit, String machine, Instant acquiredAt, Instant expiresAt) {

    public boolean live(Instant now) {
        return expiresAt.isAfter(now);
    }
}
