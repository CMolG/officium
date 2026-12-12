package com.javadaba.contexts.officium.domain.ports;

/** What semantic doc search reports (JAVA-1669). Never carries page or query text, only counts and a closed reason. */
public interface DocSemanticMetrics {

    DocSemanticMetrics NONE = new DocSemanticMetrics() {
        @Override
        public void embedded(int sections, long tokens) {
        }

        @Override
        public void fallback(String reason) {
        }

        @Override
        public void stalePages(long count) {
        }
    };

    void embedded(int sections, long tokens);

    /** A hybrid query answered lexically; {@code reason} is one of disabled, blank, unavailable, no_match. */
    void fallback(String reason);

    /** Pages still waiting to be chunked after a sweep run. */
    void stalePages(long count);

    /** How long one leg of a hybrid query took; {@code leg} is one of embed, read, scan. */
    default void latency(String leg, long nanos) {
    }
}
