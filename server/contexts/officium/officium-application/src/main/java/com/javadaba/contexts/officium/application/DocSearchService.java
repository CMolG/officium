package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.javadaba.contexts.officium.domain.DocFrontmatterFields;
import com.javadaba.contexts.officium.domain.DocHybrid;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.DocPageSummary;
import com.javadaba.contexts.officium.domain.DocSearchQuery;
import com.javadaba.contexts.officium.domain.DocSnippet;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import com.javadaba.contexts.officium.domain.ports.DocSearchPort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ranked full-text search over a project's documentation and Officium's own pages (JAVA-800,
 * contract §8.7). Officium's pages are filtered here with the same rules the database applies to a
 * project's, then both go through one statement so one ranking covers them. With the semantic flag on,
 * {@code hybrid} mode fuses that ranking with the chunk vectors' (JAVA-1669).
 */
@ApplicationScoped
public class DocSearchService {

    private final DocSearchPort search;
    private final BuiltinDocs builtins;
    private final ProjectAccessGuard guard;
    private final DocSemanticSearch semantic;
    private final DocPageRepository pages;

    public DocSearchService(DocSearchPort search, BuiltinDocs builtins, ProjectAccessGuard guard,
            DocSemanticSearch semantic, DocPageRepository pages) {
        this.search = search;
        this.builtins = builtins;
        this.guard = guard;
        this.semantic = semantic;
        this.pages = pages;
    }

    /** A result: the page summary, flattened, plus the excerpt as parts (never HTML) and the best section's anchor. */
    public record Result(@JsonUnwrapped DocPageView.Summary page, List<DocSnippet.Part> snippet,
            DocFrontmatterFields frontmatter, @JsonInclude(JsonInclude.Include.NON_NULL) String section) {
    }

    public List<Result> search(UUID accountId, UUID projectId, DocSearchQuery query) {
        guard.requireAccess(projectId, accountId);
        return search.search(projectId, accountId, query, extras(query)).stream()
                .map(hit -> new Result(DocPageView.Summary.of(hit.page()), hit.snippet(), hit.frontmatter(), null))
                .toList();
    }

    /** {@code lexical} or {@code hybrid} (the default): hybrid is lexical whenever the semantic half has no answer. */
    public List<Result> search(UUID accountId, UUID projectId, DocSearchQuery query, String mode) {
        boolean hybrid = mode == null || mode.isBlank() || mode.strip().equalsIgnoreCase("hybrid");
        if (!hybrid && !mode.strip().equalsIgnoreCase("lexical")) {
            throw OfficiumException.badRequest("invalid_mode", "`mode` is one of lexical or hybrid");
        }
        List<Result> lexical = search(accountId, projectId, query);
        if (!hybrid || query.offset() > 0) {
            return lexical;
        }
        int size = query.limit() == null ? DocSearchQuery.SNIPPETS * 4 : query.limit();
        return semantic.rank(projectId, accountId, query, size).map(found -> fuse(projectId, query, lexical, found))
                .orElse(lexical);
    }

    private List<Result> fuse(UUID projectId, DocSearchQuery query, List<Result> lexical,
            List<DocSemanticSearch.Match> matches) {
        Map<String, Result> byId = new LinkedHashMap<>();
        lexical.forEach(result -> byId.put(result.page().id().toString(), result));
        Map<String, String> anchors = new HashMap<>();
        matches.forEach(match -> anchors.put(match.pageId().toString(), match.anchor()));
        int limit = query.limit() == null ? lexical.size() + matches.size() : query.limit();
        List<String> order = DocHybrid.fuse(List.copyOf(byId.keySet()),
                matches.stream().map(match -> match.pageId().toString()).toList(), limit);
        return order.stream().map(id -> withSection(byId.get(id), id, projectId, anchors.get(id)))
                .flatMap(Optional::stream).toList();
    }

    private Optional<Result> withSection(Result known, String id, UUID projectId, String anchor) {
        String section = anchor == null || anchor.isEmpty() ? null : anchor;
        if (known != null) {
            return Optional.of(new Result(known.page(), known.snippet(), known.frontmatter(), section));
        }
        return pages.findById(projectId, UUID.fromString(id)).map(page -> found(page, section));
    }

    /** A page only the semantic scan found: no excerpt, since no term matched. */
    private static Result found(DocPage page, String section) {
        DocPageSummary summary = new DocPageSummary(page.id(), page.path(), page.title(), page.version(),
                page.updatedBy(), page.updatedAt(), page.lifecycle(), page.template());
        return new Result(DocPageView.Summary.of(summary), List.of(), DocFrontmatterFields.of(page.body()), section);
    }

    /** Officium's pages are published, never archived and written by Officium: the filters follow from that. */
    private List<DocSearchPort.Extra> extras(DocSearchQuery query) {
        if (query.state() != null && !query.state().equals("published")) {
            return List.of();
        }
        return builtins.all().stream()
                .filter(page -> query.collection() == null || page.path().equals(query.collection())
                        || page.path().startsWith(query.collection() + "/"))
                .filter(page -> query.author() == null || query.author().equals(BuiltinDocs.AUTHOR.accountId()))
                .filter(page -> query.updatedAfter() == null || !page.updatedAt().isBefore(query.updatedAfter()))
                .filter(page -> query.updatedBefore() == null || !page.updatedAt().isAfter(query.updatedBefore()))
                .filter(page -> DocFrontmatterFields.matches(DocFrontmatterFields.of(page.body()), query.type(),
                        query.docStatus(), query.tags(), query.audience()))
                .map(page -> new DocSearchPort.Extra(page.id(), page.path(), page.title(), page.body(),
                        page.updatedAt(), BuiltinDocs.AUTHOR))
                .toList();
    }
}
