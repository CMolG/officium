package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocAttachment;
import com.javadaba.contexts.officium.domain.DocExportLinks;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.DocPageSummary;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.DocAttachmentRepository;
import com.javadaba.contexts.officium.domain.ports.DocNodeRepository;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import com.javadaba.platform.storage.ZipPacker;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A collection as a Markdown archive (JAVA-811, contract §8.7): the tree as folders, each page's Markdown as
 * stored, its files next to it, and the links rewritten to relative paths. {@link #prepare} does every check
 * (read access, the collection exists) so a failure is an HTTP error before the first byte; {@link Plan#writeTo}
 * then streams one page and one file at a time, so memory stays flat whatever the collection's size.
 */
@ApplicationScoped
public class DocExportService {

    private final DocPageRepository pages;
    private final DocAttachmentRepository attachments;
    private final DocNodeRepository nodes;
    private final ProjectAccessGuard guard;

    @Inject
    public DocExportService(DocPageRepository pages, DocAttachmentRepository attachments, DocNodeRepository nodes,
            ProjectAccessGuard guard) {
        this.pages = pages;
        this.attachments = attachments;
        this.nodes = nodes;
        this.guard = guard;
    }

    /** What an export wrote: the figures its log line and metrics carry. */
    public record Stats(int pages, int files, long bytes) {
    }

    /** A checked export, ready to stream. */
    public final class Plan {
        private final UUID accountId;
        private final UUID projectId;
        private final String collection;
        private final List<DocPageSummary> readable;
        private final List<String> archived;
        private final boolean listArchived;

        private Plan(UUID accountId, UUID projectId, String collection, List<DocPageSummary> readable,
                List<String> archived, boolean listArchived) {
            this.accountId = accountId;
            this.projectId = projectId;
            this.collection = collection;
            this.readable = readable;
            this.archived = archived;
            this.listArchived = listArchived;
        }

        public String collection() {
            return collection;
        }

        /** The file name the browser saves it under: the collection's last segment. */
        public String fileName() {
            return collection.substring(collection.lastIndexOf('/') + 1) + ".zip";
        }

        /** Streams the archive; on a failure it throws without finishing the zip, so it never reads as complete. */
        public Stats writeTo(OutputStream out) throws IOException {
            ZipPacker zip = new ZipPacker(out);
            Map<UUID, List<DocAttachment>> filesByPage = new LinkedHashMap<>();
            Set<String> paths = new HashSet<>();
            Set<String> fileEntries = new HashSet<>();
            for (DocPageSummary page : readable) {
                paths.add(page.path());
                List<DocAttachment> files = attachments.listByPage(page.id());
                filesByPage.put(page.id(), files);
                files.forEach(f -> fileEntries.add(DocExportLinks.fileEntry(page.path(), f.name())));
            }
            zip.put("README.md", utf8(readme()), true);
            int pageCount = 0;
            int fileCount = 0;
            for (DocPageSummary summary : readable) {
                DocPage page = pages.find(projectId, summary.path()).filter(p -> p.visibleTo(accountId)).orElse(null);
                if (page == null) {
                    continue;
                }
                zip.put(DocExportLinks.pageEntry(page.path()),
                        utf8(DocExportLinks.rewrite(page.path(), page.body(), paths, fileEntries)), true);
                pageCount++;
                for (DocAttachment file : filesByPage.get(summary.id())) {
                    byte[] data = attachments.readData(file.id()).orElse(null);
                    if (data != null) {
                        zip.put(DocExportLinks.fileEntry(page.path(), file.name()), new ByteArrayInputStream(data),
                                file.kind() != DocAttachment.Kind.IMAGE);
                        fileCount++;
                    }
                }
            }
            zip.close();
            return new Stats(pageCount, fileCount, zip.written());
        }

        private String readme() {
            StringBuilder text = new StringBuilder("# ").append(collection).append("\n\nExported from Officium: ")
                    .append(readable.size()).append(" pages. Links between pages and to files are relative.\n");
            if (!archived.isEmpty()) {
                text.append("\n## Left out: archived pages\n\n");
                if (listArchived) {
                    archived.forEach(path -> text.append("- ").append(path).append('\n'));
                } else {
                    text.append(archived.size()).append(" archived pages are not part of this export.\n");
                }
            }
            return text.toString();
        }
    }

    /** Checks access and that the collection exists; throws the 404 a reader without access gets, before any byte. */
    public Plan prepare(UUID accountId, UUID projectId, String collection) {
        ProjectAccessGuard.Access access = guard.requireAccess(projectId, accountId);
        String normalized = DocPage.normalizePath(collection);
        if (DocPage.isBuiltin(normalized)) {
            throw notFound();
        }
        List<DocPageSummary> readable = pages.list(projectId, accountId).stream()
                .filter(p -> within(p.path(), normalized)).sorted(Comparator.comparing(DocPageSummary::path)).toList();
        List<String> archived = pages.listArchived(projectId).stream().map(DocPageSummary::path)
                .filter(path -> within(path, normalized))
                .filter(path -> pages.find(projectId, path).filter(p -> p.visibleTo(accountId)).isPresent())
                .sorted().toList();
        if (readable.isEmpty() && archived.isEmpty() && nodes.find(projectId, normalized).isEmpty()) {
            throw notFound();
        }
        return new Plan(accountId, projectId, normalized, readable, archived, access.role().atLeast(Role.EDITOR));
    }

    private static boolean within(String path, String collection) {
        return path.equals(collection) || path.startsWith(collection + "/");
    }

    private static OfficiumException notFound() {
        return OfficiumException.notFound("doc_collection_not_found", "No such collection");
    }

    private static InputStream utf8(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
