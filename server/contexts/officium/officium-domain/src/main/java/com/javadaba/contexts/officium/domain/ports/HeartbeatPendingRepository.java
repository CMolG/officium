package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.HeartbeatPending;

import java.time.Instant;
import java.util.Optional;

/** The tokens waiting for an account to approve them (JAVA-2177), by the hash of their pairing handle. */
public interface HeartbeatPendingRepository {

    void save(HeartbeatPending pending);

    /** Deletes and returns the live row of that handle in one statement, so two approvals cannot both win. */
    Optional<HeartbeatPending> take(String pairingHash, Instant now);

    int countLive(Instant now);

    void deleteExpired(Instant now);
}
