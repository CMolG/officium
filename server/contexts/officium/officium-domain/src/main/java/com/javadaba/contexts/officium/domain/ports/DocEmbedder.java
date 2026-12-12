package com.javadaba.contexts.officium.domain.ports;

import java.util.List;

/**
 * Turns texts into vectors for semantic search (JAVA-1669). Vectors come back truncated to the stored dimensions
 * and of unit length. Any failure, a missing key and a timeout included, is {@link Unavailable}: search falls
 * back to the lexical ranking and the indexer waits for the next run.
 */
public interface DocEmbedder {

    /** The vectors in input order, and the tokens the provider billed. */
    record Embedded(List<float[]> vectors, int tokens) {
    }

    /** The provider cannot answer now; never shown to a caller. */
    class Unavailable extends RuntimeException {

        public Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }

    boolean available();

    Embedded embed(List<String> texts);
}
