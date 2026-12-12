package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A file attached to a card. Since JAVA-3090 (owner decision, 2026-12-09) its bytes live on our server:
 * {@code stored} is true, {@code size} is what was sent, and {@code storedBytes} is what was kept after an
 * image was reduced for AI reading. A row from the machine era (JDB-242) has a {@code path} on that machine
 * and no bytes here: {@code stored} is false.
 */
public record CardAttachment(UUID id, UUID cardId, String name, long size, String contentType, String path,
        Instant createdAt, boolean stored, long storedBytes, int width, int height) {

    /** A machine-era row: a path on the project's machine, no bytes on the server. */
    public CardAttachment(UUID id, UUID cardId, String name, long size, String contentType, String path,
            Instant createdAt) {
        this(id, cardId, name, size, contentType, path, createdAt, false, 0, 0, 0);
    }

    /** A file whose bytes this server keeps. */
    public static CardAttachment stored(UUID id, UUID cardId, String name, long sentBytes, String contentType,
            Instant createdAt, long storedBytes, int width, int height) {
        return new CardAttachment(id, cardId, name, sentBytes, contentType, null, createdAt, true, storedBytes, width,
                height);
    }
}
