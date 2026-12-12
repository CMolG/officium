package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.UnitLease;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Persisted unit leases (card://JAVA-2188): a deploy restarts the API, so a lease cannot live in memory. */
public interface UnitLeaseRepository {

    /** First wins: true when {@code machine} holds the unit after the call (free, lapsed or already its own). */
    boolean acquire(UUID projectId, String unit, String machine, Instant now, Instant expiresAt);

    /** Moves the expiry of every live lease {@code machine} holds; returns how many. */
    int renew(String machine, Instant now, Instant expiresAt);

    /** Drops {@code machine}'s lease on the unit; another machine's lease stays. */
    void release(UUID projectId, String unit, String machine);

    /** The leases not yet lapsed at {@code now}. */
    List<UnitLease> live(UUID projectId, Instant now);
}
