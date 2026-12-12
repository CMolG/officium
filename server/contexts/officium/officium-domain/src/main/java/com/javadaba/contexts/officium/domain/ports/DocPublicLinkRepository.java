package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.DocPublicLink;

import java.util.Optional;
import java.util.UUID;

/** The public links of documentation pages (JAVA-807): at most one per page. */
public interface DocPublicLinkRepository {

    Optional<DocPublicLink> findByPage(UUID pageId);

    Optional<DocPublicLink> findByTokenHash(String tokenHash);

    /** {@code false} when the page already has a link (two enables raced: the first one wins). */
    boolean insert(DocPublicLink link);

    /** {@code true} when a link was removed. */
    boolean deleteByPage(UUID pageId);
}
