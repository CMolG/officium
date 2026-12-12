package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.CardAttachment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CardAttachmentRepository {

    CardAttachment insert(CardAttachment attachment);

    /** A file whose bytes this server keeps (JAVA-3090). */
    CardAttachment insertStored(CardAttachment attachment, byte[] data, String sha256, Actor createdBy);

    Optional<CardAttachment> findById(UUID cardId, UUID attachmentId);

    /** The kept bytes; empty for a machine-era row or an unknown id. */
    Optional<byte[]> readData(UUID cardId, UUID attachmentId);

    List<CardAttachment> listByCard(UUID cardId);

    void delete(UUID cardId, UUID attachmentId);
}
