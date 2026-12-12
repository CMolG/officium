package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.CardAttachment;

import java.time.Instant;
import java.util.UUID;

/**
 * A card's file as the board shows it. {@code stored} is true when its bytes live on our server (JAVA-3090):
 * {@code GET /officium/v1/projects/{id}/cards/{key}/attachments/{attachmentId}} serves them, at {@code storedBytes}
 * and, for an image, {@code width} x {@code height}. A machine-era row (JDB-242) has a {@code path} on the project's
 * machine instead, and {@code stored} false.
 */
public record AttachmentView(UUID id, UUID cardId, String name, long size, String contentType, String path,
        Instant createdAt, boolean stored, long storedBytes, int width, int height) {

    public static AttachmentView of(CardAttachment attachment) {
        return new AttachmentView(attachment.id(), attachment.cardId(), attachment.name(), attachment.size(),
                attachment.contentType(), attachment.path(), attachment.createdAt(), attachment.stored(),
                attachment.storedBytes(), attachment.width(), attachment.height());
    }
}
