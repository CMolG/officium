package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.AttachmentContentTypes;
import com.javadaba.contexts.officium.domain.AttachmentPaths;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardAttachment;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.StorageUsage;
import com.javadaba.contexts.officium.domain.ports.CardAttachmentRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A card's files. Since JAVA-3090 (owner decision, 2026-12-09) their bytes live on our server, in
 * {@code officium_card_attachment.data}: {@link #upload} sniffs the content, reduces an image to the lightest
 * file an AI can still read ({@link AttachmentPreparation.Reduction#AI_READABLE}) and counts what it keeps toward
 * the owner's storage. ≤10 MB per file over REST, 5 MB over the MCP, allowlisted content types.
 *
 * <p>The machine tunnel of JDB-242 ({@link #beginUpload}, {@link #completeUpload}, {@link #beginDownload}) still
 * serves the rows it wrote, which keep a {@code path} and no bytes, until its retirement card removes it.
 */
@ApplicationScoped
public class CardAttachmentService {

    public static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    public static final long MCP_MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_NAME_LENGTH = 200;

    private final CardAttachmentRepository attachments;
    private final CardRepository cards;
    private final ProjectAccessGuard guard;
    private final CardIds cardIds;
    private final ActivityPublisher activity;
    private final ProjectMachineService machines;
    private final StorageQuotaService quota;
    private final AttachmentPreparation preparation;
    private final Clock clock;

    @Inject
    public CardAttachmentService(CardAttachmentRepository attachments, CardRepository cards, ProjectAccessGuard guard,
            CardService cardService, ActivityPublisher activity, ProjectMachineService machines,
            StorageQuotaService quota, AttachmentPreparation preparation) {
        this(attachments, cards, guard, new CardIds() {
            @Override
            public UUID resolve(UUID accountId, UUID projectId, String keyOrId) {
                return cardService.resolveCardId(accountId, projectId, keyOrId);
            }

            @Override
            public void reindex(Card card) {
                cardService.reindex(card);
            }
        }, activity, machines, quota, preparation);
    }

    /** What this service needs of {@link CardService}: a card's id as the caller may see it, and its reindex. */
    interface CardIds {
        UUID resolve(UUID accountId, UUID projectId, String keyOrId);

        void reindex(Card card);
    }

    CardAttachmentService(CardAttachmentRepository attachments, CardRepository cards, ProjectAccessGuard guard,
            CardIds cardIds, ActivityPublisher activity, ProjectMachineService machines, StorageQuotaService quota,
            AttachmentPreparation preparation) {
        this.attachments = attachments;
        this.cards = cards;
        this.guard = guard;
        this.cardIds = cardIds;
        this.activity = activity;
        this.machines = machines;
        this.quota = quota;
        this.preparation = preparation;
        this.clock = Clock.systemUTC();
    }

    /** A kept file and its bytes. */
    public record Content(CardAttachment attachment, byte[] data) {
    }

    /** Keeps a file on the server; an image is reduced for AI reading first. */
    public CardAttachment upload(UUID accountId, UUID projectId, String keyOrId, String fileName, String declaredType,
            byte[] bytes, long maxBytes, Actor actor) {
        var access = guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        UUID cardId = cardIds.resolve(accountId, projectId, keyOrId);
        if (bytes == null || bytes.length == 0) {
            throw OfficiumException.badRequest("attachment_empty", "The file is empty");
        }
        if (bytes.length > maxBytes) {
            throw new OfficiumException("attachment_too_large", String.format(Locale.ROOT,
                    "The file is %.1f MB; a card takes files up to %d MB", bytes.length / 1048576.0,
                    maxBytes / 1048576), 413);
        }
        String name = name(fileName);
        AttachmentPreparation.Prepared prepared = preparation.prepare(bytes, declaredType,
                AttachmentPreparation.Reduction.AI_READABLE);
        quota.requireRoom(access.project(), prepared.data().length + StorageUsage.bytesOf(name));
        Instant now = Instant.now(clock);
        CardAttachment saved = attachments.insertStored(CardAttachment.stored(UUID.randomUUID(), cardId, name,
                bytes.length, prepared.contentType(), now, prepared.data().length, prepared.width(), prepared.height()),
                prepared.data(), AttachmentPreparation.sha256(prepared.data()), actor);
        recordAdded(projectId, cardId, saved, actor, now);
        return saved;
    }

    /** Every reader of the card can read its files. A machine-era row has no bytes here. */
    public Content read(UUID accountId, UUID projectId, String keyOrId, UUID attachmentId) {
        UUID cardId = cardIds.resolve(accountId, projectId, keyOrId);
        CardAttachment attachment = attachments.findById(cardId, attachmentId)
                .orElseThrow(CardAttachmentService::notFound);
        if (!attachment.stored()) {
            throw new OfficiumException("attachment_on_machine", "\"" + attachment.name() + "\" was kept on the "
                    + "project's machine before attachments moved to Officium: attach it again", 410);
        }
        byte[] data = attachments.readData(cardId, attachmentId).orElseThrow(CardAttachmentService::notFound);
        return new Content(attachment, data);
    }

    private static String name(String fileName) {
        String name = fileName == null ? "" : fileName.strip();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        name = name.substring(slash + 1).replaceAll("\\p{Cntrl}", "");
        if (name.isBlank()) {
            return "file";
        }
        return name.length() > MAX_NAME_LENGTH ? name.substring(name.length() - MAX_NAME_LENGTH) : name;
    }

    private static OfficiumException notFound() {
        return OfficiumException.notFound("attachment_not_found", "No such attachment");
    }

    private void recordAdded(UUID projectId, UUID cardId, CardAttachment saved, Actor actor, Instant now) {
        // A file a person attaches is often the very thing a "needs a person" card asked for.
        Card card = touchCard(projectId, cardId, actor, true);
        String cardKey = card == null ? null : card.key();
        activity.record(projectId, cardId, cardKey, actor, "card.attachment",
                "Attachment \"" + saved.name() + "\" added", now);
        activity.publish("card.attachment", projectId, cardId, cardKey, null, actor, now);
    }

    public List<CardAttachment> list(UUID accountId, UUID projectId, String keyOrId) {
        UUID cardId = cardIds.resolve(accountId, projectId, keyOrId);
        return attachments.listByCard(cardId);
    }

    /** Validates an upload before any byte moves, and fixes the path the machine must write to. */
    public UploadTicket beginUpload(UUID accountId, UUID projectId, String keyOrId, String fileName,
            String contentType, long size, Actor actor) {
        var access = guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        UUID cardId = cardIds.resolve(accountId, projectId, keyOrId);
        if (size <= 0) {
            throw OfficiumException.badRequest("empty_attachment", "The file is empty");
        }
        if (size > MAX_SIZE_BYTES) {
            throw OfficiumException.badRequest("attachment_too_large", "Attachments are capped at 10MB");
        }
        String type = contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
        if (!AttachmentContentTypes.ALLOWED.contains(type)) {
            throw OfficiumException.badRequest("attachment_type_not_allowed",
                    "Content type " + type + " is not allowed");
        }
        String name = fileName == null || fileName.isBlank() ? "file" : fileName.strip();
        UUID attachmentId = UUID.randomUUID();
        String path = AttachmentPaths.forUpload(requireCard(projectId, cardId).key(), name, attachmentId);
        quota.requireRoom(access.project(), StorageUsage.bytesOf(name, path));
        String machine = machines.requireConnection(projectId);
        return new UploadTicket(attachmentId, projectId, cardId, name, size, type, path, machine, actor);
    }

    /** The machine stored the file: the attachment exists from now on. */
    public CardAttachment completeUpload(UploadTicket ticket, long storedSize) {
        if (storedSize != ticket.size()) {
            throw OfficiumException.badRequest("attachment_size_mismatch",
                    "The machine stored " + storedSize + " bytes, " + ticket.size() + " were announced");
        }
        Instant now = Instant.now(clock);
        CardAttachment saved = attachments.insert(new CardAttachment(ticket.attachmentId(), ticket.cardId(),
                ticket.name(), ticket.size(), ticket.contentType(), ticket.path(), now));
        recordAdded(ticket.projectId(), ticket.cardId(), saved, ticket.actor(), now);
        return saved;
    }

    /** Readers can open an attachment; the machine must be online to serve it. */
    public DownloadTicket beginDownload(UUID accountId, UUID projectId, String keyOrId, UUID attachmentId) {
        UUID cardId = cardIds.resolve(accountId, projectId, keyOrId);
        CardAttachment attachment = attachments.findById(cardId, attachmentId)
                .orElseThrow(CardAttachmentService::notFound);
        return new DownloadTicket(attachment, machines.requireConnection(projectId));
    }

    /** @return the removed attachment, so the caller can ask the machine to delete its file. */
    public CardAttachment delete(UUID accountId, UUID projectId, String keyOrId, UUID attachmentId, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        UUID cardId = cardIds.resolve(accountId, projectId, keyOrId);
        CardAttachment attachment = attachments.findById(cardId, attachmentId)
                .orElseThrow(CardAttachmentService::notFound);
        attachments.delete(cardId, attachmentId);
        touchCard(projectId, cardId, actor, false);
        return attachment;
    }

    private Card requireCard(UUID projectId, UUID cardId) {
        return cards.findById(projectId, cardId)
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No such card"));
    }

    /** {@code addsContent}: a person doing this counts as a human edit of the card. */
    private Card touchCard(UUID projectId, UUID cardId, Actor actor, boolean addsContent) {
        Card current = cards.findById(projectId, cardId).orElse(null);
        if (current == null) {
            return null;
        }
        Instant now = Instant.now(clock);
        Card touched = addsContent ? current.editedBy(actor, now) : current.touched(actor, now);
        cards.updateIfVersion(touched, current.version());
        cardIds.reindex(touched);
        return touched;
    }

    /** An upload the API has accepted; lives only as long as its transfer. */
    public record UploadTicket(UUID attachmentId, UUID projectId, UUID cardId, String name, long size,
            String contentType, String path, String machineConnectionId, Actor actor) {
    }

    public record DownloadTicket(CardAttachment attachment, String machineConnectionId) {
    }
}
