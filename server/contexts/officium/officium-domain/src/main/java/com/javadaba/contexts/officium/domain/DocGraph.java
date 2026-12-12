package com.javadaba.contexts.officium.domain;

import java.util.List;

/**
 * The pages around one page, linked by {@code doc://}, relative {@code .md} and {@code related} references
 * (JAVA-2245). {@code missing} nodes are targets the caller cannot read; they carry only the path as written.
 */
public record DocGraph(String path, List<Node> nodes, List<Edge> edges, boolean truncated) {

    /** At most this many nodes; a graph cut by it says {@code truncated}. */
    public static final int MAX_NODES = 200;
    public static final int MAX_DEPTH = 2;

    /** {@code state} is published, draft or archived; null on a missing node, which has no title either. */
    public record Node(String path, String title, String state, boolean missing) {
    }

    public record Edge(String from, String to, int line) {
    }

    /** Which edges to follow from a page. */
    public enum Direction {
        IN, OUT, BOTH;

        public static Direction of(String raw) {
            if (raw == null || raw.isBlank()) {
                return BOTH;
            }
            try {
                return valueOf(raw.strip().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw OfficiumException.badRequest("invalid_direction", "`direction` is in, out or both");
            }
        }

        public boolean in() {
            return this != OUT;
        }

        public boolean out() {
            return this != IN;
        }
    }

    public static int depth(Integer raw) {
        int depth = raw == null ? 1 : raw;
        if (depth < 1 || depth > MAX_DEPTH) {
            throw OfficiumException.badRequest("invalid_depth", "`depth` is 1 or " + MAX_DEPTH);
        }
        return depth;
    }
}
