package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocAttachment;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.DocPublicLink;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.PublicDocBody;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.DocAttachmentRepository;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import com.javadaba.contexts.officium.domain.ports.DocPublicLinkRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A page shared to the web through a link (JAVA-807, contract §8.7). Owners and editors turn it on and off,
 * any member sees whether it is on, and anyone holding the token reads the page, nothing else. Only the
 * token's hash is stored, so the address is shown once, on the call that creates the link. Moving to the
 * trash revokes it (see {@link #revoke}); archiving, renaming and moving keep it, because it follows the id.
 */
@ApplicationScoped
public class DocPublicLinkService {

    private final DocPageRepository pages;
    private final DocPublicLinkRepository links;
    private final DocAttachmentRepository attachments;
    private final ProjectAccessGuard guard;
    private final Clock clock;
    private final String siteUrl;
    private final String apiUrl;

    @Inject
    public DocPublicLinkService(DocPageRepository pages, DocPublicLinkRepository links,
            DocAttachmentRepository attachments, ProjectAccessGuard guard,
            @ConfigProperty(name = "javadaba.officium.public-site-url", defaultValue = "https://javadaba.com/officium") String siteUrl,
            @ConfigProperty(name = "javadaba.officium.public-api-url", defaultValue = "https://javadaba.com/api") String apiUrl) {
        this(pages, links, attachments, guard, Clock.systemUTC(), siteUrl, apiUrl);
    }

    DocPublicLinkService(DocPageRepository pages, DocPublicLinkRepository links, DocAttachmentRepository attachments,
            ProjectAccessGuard guard, Clock clock, String siteUrl, String apiUrl) {
        this.pages = pages;
        this.links = links;
        this.attachments = attachments;
        this.guard = guard;
        this.clock = clock;
        this.siteUrl = siteUrl;
        this.apiUrl = apiUrl;
    }

    /** {@code url} is set only on the call that made the link: the token is not kept, so it cannot be shown again. */
    public record State(boolean enabled, String url) {
    }

    public State state(UUID accountId, UUID projectId, String path) {
        guard.requireAccess(projectId, accountId);
        DocPage page = requirePage(accountId, projectId, path);
        return new State(links.findByPage(page.id()).isPresent(), null);
    }

    public State enable(UUID accountId, UUID projectId, String path) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        DocPage page = requirePage(accountId, projectId, path);
        if (!page.lifecycle().published()) {
            throw OfficiumException.conflict("doc_not_published", "A draft cannot be shared: publish the page first");
        }
        if (links.findByPage(page.id()).isPresent()) {
            return new State(true, null);
        }
        DocPublicLink.Minted minted = DocPublicLink.mint(projectId, page.id(), accountId, Instant.now(clock));
        if (!links.insert(minted.link())) {
            return new State(true, null);
        }
        return new State(true, siteUrl + "/s/" + minted.token());
    }

    public State disable(UUID accountId, UUID projectId, String path) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        links.deleteByPage(requirePage(accountId, projectId, path).id());
        return new State(false, null);
    }

    /** Called when a page goes to the trash: the link does not come back with a restore. */
    public void revoke(UUID pageId) {
        links.deleteByPage(pageId);
    }

    /** What the token opens, or empty for a token that never existed, was turned off or whose page is gone. */
    public Optional<PublicDocView> read(String token) {
        return open(token).map(found -> view(token, found));
    }

    public Optional<PublicFile> file(String token, String name) {
        return open(token).flatMap(found -> attachments.find(found.id(), name)
                .flatMap(a -> attachments.readData(a.id()).map(data -> new PublicFile(a.contentType(), data))));
    }

    /** One file's bytes and type. */
    public record PublicFile(String contentType, byte[] data) {
    }

    private Optional<DocPage> open(String token) {
        if (token == null || token.length() > 100) {
            return Optional.empty();
        }
        return links.findByTokenHash(DocPublicLink.hash(token))
                .flatMap(link -> pages.findById(link.projectId(), link.pageId()))
                .filter(page -> page.lifecycle().published() && !page.lifecycle().trashed());
    }

    private PublicDocView view(String token, DocPage page) {
        String base = apiUrl + "/officium/v1/public/docs/" + token + "/files/";
        List<PublicDocView.File> files = attachments.listByPage(page.id()).stream()
                .map((DocAttachment a) -> new PublicDocView.File(a.name(), a.contentType())).toList();
        return new PublicDocView(page.title(), PublicDocBody.of(page.body(), page.path(), name -> base + name),
                page.updatedAt(), files);
    }

    private DocPage requirePage(UUID accountId, UUID projectId, String path) {
        String normalized = DocPage.normalizePath(path);
        if (DocPage.isBuiltin(normalized)) {
            throw OfficiumException.forbidden("builtin_doc_read_only",
                    "Officium's own pages are public already and cannot be shared from a project");
        }
        return pages.find(projectId, normalized).filter(page -> page.visibleTo(accountId))
                .orElseThrow(() -> OfficiumException.notFound("doc_not_found", "No page at \"" + normalized + "\""));
    }
}
