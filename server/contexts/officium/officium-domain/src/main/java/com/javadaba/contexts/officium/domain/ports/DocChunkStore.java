package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.DocSearchQuery;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The section chunks of the pages with their vectors, and the day's embedding spend (JAVA-1669). */
public interface DocChunkStore {

    /** A chunk as stored. */
    record Stored(int ord, String heading, String anchor, String text, float[] vector) {
    }

    /** A chunk a search may rank: where it is and its vector, never its text. */
    record Candidate(UUID pageId, String path, String anchor, float[] vector) {
    }

    /** A page whose chunks do not match its present version. */
    record Unchunked(UUID id, UUID projectId, String body, int version, boolean published) {

        public Unchunked(UUID id, UUID projectId, String body, int version) {
            this(id, projectId, body, version, true);
        }
    }

    List<Unchunked> unchunked(int limit);

    /** How many pages wait for their chunks. */
    long unchunkedCount();

    /** The vectors already stored for the page, keyed by {@link #key}: an unchanged section is never embedded again. */
    Map<String, float[]> vectorsOf(UUID pageId);

    static String key(String heading, String text) {
        return heading + "\n" + text;
    }

    /** Replaces the page's chunks if it is still at {@code version}; {@code false} if it moved on. */
    boolean replace(UUID pageId, UUID projectId, int version, List<Stored> chunks);

    /** The chunks of the published pages the caller may see and the query's filters let through. */
    List<Candidate> candidates(UUID projectId, UUID accountId, DocSearchQuery filters);

    long tokensOn(LocalDate day);

    void addTokens(LocalDate day, long tokens);
}
