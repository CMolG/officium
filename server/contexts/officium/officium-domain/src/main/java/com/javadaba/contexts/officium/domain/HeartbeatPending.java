package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A heartbeat token a machine asked for before any account approved it (JAVA-2177, the shape of RFC
 * 8628): the machine holds the token, and the account that is signed in approves it by the pairing
 * handle the machine printed. Until then it is not a device and authorizes nothing. Only the hashes
 * are kept.
 */
public record HeartbeatPending(UUID id, String tokenHash, String pairingHash, String machine, Instant expiresAt,
        Instant createdAt) {

    /** Tells a pairing handle apart from a token or a setup code. */
    public static final String PREFIX = "ofhp_";

    public HeartbeatPending {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tokenHash, "tokenHash");
        Objects.requireNonNull(pairingHash, "pairingHash");
        Objects.requireNonNull(expiresAt, "expiresAt");
        Objects.requireNonNull(createdAt, "createdAt");
    }
}
