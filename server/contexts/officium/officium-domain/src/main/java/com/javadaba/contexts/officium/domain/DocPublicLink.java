package com.javadaba.contexts.officium.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * A page shared to the web (JAVA-807). The token is 256 bits from a per-call {@link SecureRandom}
 * (invariant 8) and only its SHA-256 is kept: the link cannot be rebuilt from the database.
 */
public record DocPublicLink(UUID id, UUID projectId, UUID pageId, String tokenHash, UUID createdBy,
        Instant createdAt) {

    /** What {@link #mint} hands back: the token to show once, and the link to store. */
    public record Minted(String token, DocPublicLink link) {
    }

    public static Minted mint(UUID projectId, UUID pageId, UUID createdBy, Instant now) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new Minted(token, new DocPublicLink(UUID.randomUUID(), projectId, pageId, hash(token), createdBy, now));
    }

    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is always present", ex);
        }
    }
}
