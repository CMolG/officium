package com.javadaba.contexts.officium.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Hybrid ranking for {@code docs.search} (JAVA-1669): reciprocal rank fusion of the lexical list and the
 * semantic one, {@code 1 / (K + rank)} summed per page. A page missing from one list is scored by the other
 * alone; a tie keeps the lexical order, which is the order the lists were first seen in.
 */
public final class DocHybrid {

    /** The usual constant of reciprocal rank fusion. */
    public static final int K = 60;

    private DocHybrid() {
    }

    public static List<String> fuse(List<String> lexical, List<String> semantic, int limit) {
        Map<String, Double> scores = new LinkedHashMap<>();
        add(scores, lexical);
        add(scores, semantic);
        return scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    private static void add(Map<String, Double> scores, List<String> ranked) {
        for (int i = 0; i < ranked.size(); i++) {
            scores.merge(ranked.get(i), 1.0 / (K + i + 1), Double::sum);
        }
    }
}
