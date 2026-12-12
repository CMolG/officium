package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.DocFrontmatterFields;

import java.util.List;
import java.util.UUID;

/** The frontmatter columns of the pages, for the pages written before they existed (JAVA-2245). */
public interface DocFrontmatterRepository {

    /** A page whose frontmatter was never indexed at its present version. */
    record Unindexed(UUID id, String body, int version) {
    }

    List<Unindexed> unindexed(int limit);

    /** Writes the fields if the page is still at {@code version}; {@code false} if it moved on. */
    boolean index(UUID pageId, int version, DocFrontmatterFields fields);
}
