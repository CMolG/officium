package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.DocAttachment;
import com.javadaba.contexts.officium.domain.DocAttachmentGarbage;
import com.javadaba.contexts.officium.domain.DocFileRefs;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.DocAttachmentRepository;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The files and images of a documentation page (JAVA-798, ADR 0023). The bytes live in the
 * database; an image is reduced on the server, in Java, before it is kept, so what is stored is
 * never larger than what was sent and never carries its EXIF, GPS or XMP.
 *
 * <p>Who may read a file is who may read its page (an unpublished draft is its creator's, a
 * trashed page answers 404); who may add or delete one is who may edit pages. A page is never
 * trusted with a remote image: the only addressing is {@code doc://<page>/_files/<name>}.
 *
 * <p>A moved page keeps its files, and links are never rewritten (JAVA-792, ADR 0022): reads and the sweep
 * follow a redirect from an old path, writes don't.
 */
@ApplicationScoped
public class DocAttachmentService {

    public static final long REST_MAX_BYTES = 10L * 1024 * 1024;
    public static final long MCP_MAX_BYTES = 5L * 1024 * 1024;

    private final DocPageRepository docs;
    private final DocAttachmentRepository attachments;
    private final ProjectAccessGuard guard;
    private final DocRedirectResolver redirects;
    private final StorageQuotaService quota;
    private final AttachmentPreparation preparation;
    private final Clock clock;

    @Inject
    public DocAttachmentService(DocPageRepository docs, DocAttachmentRepository attachments,
            ProjectAccessGuard guard, DocRedirectResolver redirects, StorageQuotaService quota,
            AttachmentPreparation preparation) {
        this(docs, attachments, guard, redirects, quota, preparation, Clock.systemUTC());
    }

    DocAttachmentService(DocPageRepository docs, DocAttachmentRepository attachments, ProjectAccessGuard guard,
            DocRedirectResolver redirects, StorageQuotaService quota, long maxPixels, int concurrency, long busyWait,
            Clock clock) {
        this(docs, attachments, guard, redirects, quota, new AttachmentPreparation(maxPixels, concurrency, busyWait),
                clock);
    }

    DocAttachmentService(DocPageRepository docs, DocAttachmentRepository attachments, ProjectAccessGuard guard,
            DocRedirectResolver redirects, StorageQuotaService quota, AttachmentPreparation preparation, Clock clock) {
        this.docs = docs;
        this.attachments = attachments;
        this.guard = guard;
        this.redirects = redirects;
        this.quota = quota;
        this.preparation = preparation;
        this.clock = clock;
    }

    /** What an upload answers: the stored file, the reference to write into the page, and the saving. */
    public record Uploaded(DocAttachment attachment, String uri, boolean reduced) {
    }

    /** A file to serve: its row and its bytes. */
    public record Content(DocAttachment attachment, byte[] data) {
    }

    public List<DocAttachment> list(UUID accountId, UUID projectId, String path) {
        return attachments.listByPage(readablePage(accountId, projectId, path).id());
    }

    /** A file's row alone, for a conditional read that never loads its bytes. */
    public DocAttachment meta(UUID accountId, UUID projectId, String path, String name) {
        return attachments.find(readablePage(accountId, projectId, path).id(), name)
                .orElseThrow(DocAttachmentService::notFound);
    }

    public Content read(UUID accountId, UUID projectId, String path, String name) {
        DocPage page = readablePage(accountId, projectId, path);
        DocAttachment attachment = attachments.find(page.id(), name).orElseThrow(DocAttachmentService::notFound);
        byte[] data = attachments.readData(attachment.id()).orElseThrow(DocAttachmentService::notFound);
        return new Content(attachment, data);
    }

    public Uploaded upload(UUID accountId, UUID projectId, String path, String name, String declaredType,
            byte[] bytes, long maxBytes, Actor actor) {
        String normalized = DocPage.normalizePath(path);
        guard.requireAccess(projectId, accountId);
        if (DocPage.isBuiltin(normalized)) {
            throw OfficiumException.forbidden("builtin_doc_read_only", "Pages under \"" + DocPage.BUILTIN_PREFIX
                    + "/\" are Officium's own documentation: nobody can add files to them");
        }
        var access = guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        DocPage page = docs.find(projectId, normalized).filter(p -> p.visibleTo(accountId))
                .orElseThrow(DocAttachmentService::pageNotFound);
        if (page.lifecycle().archived()) {
            throw OfficiumException.conflict("doc_archived", "\"" + normalized + "\" is archived: unarchive it first");
        }
        DocAttachment.requireName(name);
        if (bytes == null || bytes.length == 0) {
            throw OfficiumException.badRequest("attachment_empty", "The file is empty");
        }
        if (bytes.length > maxBytes) {
            throw new OfficiumException("attachment_too_large", String.format(Locale.ROOT,
                    "The file is %.1f MB; a page takes files up to %d MB", bytes.length / 1048576.0,
                    maxBytes / 1048576), 413);
        }
        AttachmentPreparation.Prepared prepared = preparation.prepare(bytes, declaredType,
                AttachmentPreparation.Reduction.NO_VISIBLE_LOSS);
        quota.requireRoom(access.project(), prepared.data().length);
        DocAttachment row = new DocAttachment(UUID.randomUUID(), projectId, page.id(), name, prepared.kind(),
                prepared.contentType(), bytes.length, prepared.data().length, prepared.width(), prepared.height(),
                AttachmentPreparation.sha256(prepared.data()), actor, Instant.now(clock));
        if (!attachments.insert(row, prepared.data())) {
            throw OfficiumException.conflict("attachment_exists", "\"" + name + "\" is already attached to this page: "
                    + "delete it first, or give the new file another name");
        }
        return new Uploaded(row, DocFileRefs.uri(normalized, name), prepared.data().length < bytes.length);
    }

    public void delete(UUID accountId, UUID projectId, String path, String name) {
        String normalized = DocPage.normalizePath(path);
        guard.requireAccess(projectId, accountId);
        if (DocPage.isBuiltin(normalized)) {
            throw OfficiumException.forbidden("builtin_doc_read_only", "Officium's own pages have no files to delete");
        }
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        DocPage page = docs.find(projectId, normalized).filter(p -> p.visibleTo(accountId))
                .orElseThrow(DocAttachmentService::pageNotFound);
        if (!attachments.delete(page.id(), name)) {
            throw notFound();
        }
    }

    /**
     * The hourly sweep's step: deletes the attachments, older than their grace, that no current body
     * (the trash included) and no kept revision of their project references.
     */
    public int sweep() {
        Instant now = Instant.now(clock);
        List<DocAttachment> old = attachments.listCreatedBefore(now.minus(DocAttachmentGarbage.GRACE));
        Map<UUID, List<DocAttachment>> byProject = old.stream()
                .collect(java.util.stream.Collectors.groupingBy(DocAttachment::projectId));
        int deleted = 0;
        for (var entry : byProject.entrySet()) {
            UUID projectId = entry.getKey();
            Map<String, List<UUID>> pages = new HashMap<>(attachments.pageIdsByPath(projectId));
            Set<DocAttachmentGarbage.Key> referenced = new HashSet<>();
            for (String body : attachments.bodiesReferencingFiles(projectId)) {
                for (DocFileRefs.Ref ref : DocFileRefs.in(body)) {
                    // A path no page holds may be one that moved: its files went with the page.
                    List<UUID> ids = pages.computeIfAbsent(ref.pagePath(), path -> redirects.follow(projectId, path)
                            .map(followed -> List.of(followed.page().id())).orElse(List.of()));
                    for (UUID pageId : ids) {
                        referenced.add(new DocAttachmentGarbage.Key(pageId, ref.name()));
                    }
                }
            }
            for (DocAttachment garbage : DocAttachmentGarbage.of(entry.getValue(), referenced, now)) {
                if (attachments.deleteById(garbage.id())) {
                    deleted++;
                }
            }
        }
        return deleted;
    }

    private DocPage readablePage(UUID accountId, UUID projectId, String path) {
        guard.requireAccess(projectId, accountId);
        String normalized = DocPage.normalizePath(path);
        if (DocPage.isBuiltin(normalized)) {
            throw pageNotFound();
        }
        return docs.find(projectId, normalized).filter(p -> p.visibleTo(accountId))
                .or(() -> redirects.follow(projectId, normalized).map(DocRedirectResolver.Followed::page)
                        .filter(p -> p.visibleTo(accountId)))
                .orElseThrow(DocAttachmentService::pageNotFound);
    }

    private static OfficiumException notFound() {
        return OfficiumException.notFound("attachment_not_found", "No such file on this page");
    }

    private static OfficiumException pageNotFound() {
        return OfficiumException.notFound("doc_not_found", "No such page");
    }
}
