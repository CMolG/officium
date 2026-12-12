package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocGraph;
import com.javadaba.contexts.officium.domain.ports.DocGraphPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.UUID;

/**
 * What a page links to and what links to it, to depth 1 or 2 (JAVA-2245). The root goes through {@link DocService#get}
 * so the access, redirect and draft rules are the reads' own; the neighbours follow the search's visibility.
 */
@ApplicationScoped
public class DocGraphService {

    private final DocService docs;
    private final DocGraphPort graphs;

    @Inject
    public DocGraphService(DocService docs, DocGraphPort graphs) {
        this.docs = docs;
        this.graphs = graphs;
    }

    public DocGraph graph(UUID accountId, UUID projectId, String path, Integer depth, String direction) {
        int checkedDepth = DocGraph.depth(depth);
        DocGraph.Direction checkedDirection = DocGraph.Direction.of(direction);
        DocPageView page = docs.get(accountId, projectId, path);
        if (page.builtin()) {
            return new DocGraph(page.path(), List.of(new DocGraph.Node(page.path(), page.title(), "published", false)),
                    List.of(), false);
        }
        return graphs.graph(projectId, accountId, page.id(), page.path(), checkedDepth, checkedDirection);
    }
}
