package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.DocGraph;

import java.util.UUID;

/** The link neighbourhood of a page, as far as the caller may read it (JAVA-2245). */
public interface DocGraphPort {

    DocGraph graph(UUID projectId, UUID accountId, UUID pageId, String path, int depth, DocGraph.Direction direction);
}
