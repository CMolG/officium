package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocFrontmatterFields;
import com.javadaba.contexts.officium.domain.ports.DocFrontmatterRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Fills the frontmatter columns of pages written before they existed, or by a release that did not write them
 * (JAVA-2245). Page writes keep them current themselves; this is the backfill and the net for a rolling deploy.
 */
@ApplicationScoped
public class DocFrontmatterIndexer {

    static final int BATCH = 200;

    private final DocFrontmatterRepository frontmatter;

    @Inject
    public DocFrontmatterIndexer(DocFrontmatterRepository frontmatter) {
        this.frontmatter = frontmatter;
    }

    /** One batch; returns how many pages it indexed (a page that changed meanwhile is left for the next). */
    public int run() {
        int indexed = 0;
        for (DocFrontmatterRepository.Unindexed page : frontmatter.unindexed(BATCH)) {
            if (frontmatter.index(page.id(), page.version(), DocFrontmatterFields.of(page.body()))) {
                indexed++;
            }
        }
        return indexed;
    }
}
