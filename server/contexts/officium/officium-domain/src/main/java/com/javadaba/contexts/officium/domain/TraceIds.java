package com.javadaba.contexts.officium.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * The OpenTelemetry ids of an exported card trace (card://JAVA-2160, decision 3): derived from SHA-256 of a stable
 * seed, so a resend after a failed export carries the same ids and a backend that dedupes by span id sees one span.
 */
public final class TraceIds {

    private TraceIds() {
    }

    /** 32 hex characters: the first 16 bytes of SHA-256 of {@code officium-trace:<cardId>}. */
    public static String traceId(UUID cardId) {
        return hex("officium-trace:" + cardId, 16);
    }

    /** 16 hex characters: the first 8 bytes of SHA-256 of the seed. */
    public static String spanId(String seed) {
        return hex(seed, 8);
    }

    private static String hex(String seed, int bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is part of every JDK", ex);
        }
    }
}
