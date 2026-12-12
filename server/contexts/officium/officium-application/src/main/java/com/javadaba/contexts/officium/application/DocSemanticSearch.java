package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocSearchQuery;
import com.javadaba.contexts.officium.domain.DocVectors;
import com.javadaba.contexts.officium.domain.ports.DocChunkStore;
import com.javadaba.contexts.officium.domain.ports.DocEmbedder;
import com.javadaba.contexts.officium.domain.ports.DocSemanticMetrics;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The semantic half of hybrid search (JAVA-1669): the question's vector against the chunks of the pages the caller
 * may see, an exact cosine scan, the best chunk of each page. Empty means "no semantic answer": the flag is off,
 * the provider is down or slow, or the text is blank. The caller then ranks lexically and nothing fails.
 */
@ApplicationScoped
public class DocSemanticSearch {

    /** Below this cosine a chunk is noise, not a match. */
    static final float MIN_SCORE = 0.25f;

    /** A page the scan found and the section of it that matched best. */
    public record Match(UUID pageId, String path, String anchor) {
    }

    private final boolean enabled;
    private final DocChunkStore store;
    private final DocEmbedder embedder;
    private final DocSemanticMetrics metrics;

    public DocSemanticSearch(boolean enabled, DocChunkStore store, DocEmbedder embedder) {
        this(enabled, store, embedder, DocSemanticMetrics.NONE);
    }

    @Inject
    public DocSemanticSearch(
            @ConfigProperty(name = "officium.docs.semantic.enabled", defaultValue = "false") boolean enabled,
            DocChunkStore store, DocEmbedder embedder, DocSemanticMetrics metrics) {
        this.enabled = enabled;
        this.store = store;
        this.embedder = embedder;
        this.metrics = metrics;
    }

    public boolean enabled() {
        return enabled;
    }

    public Optional<List<Match>> rank(UUID projectId, UUID accountId, DocSearchQuery query, int limit) {
        if (!enabled || query.textless() || !embedder.available()) {
            metrics.fallback(!enabled ? "disabled" : query.textless() ? "blank" : "unavailable");
            return Optional.empty();
        }
        long start = System.nanoTime();
        float[] question;
        try {
            question = embedder.embed(List.of(query.text())).vectors().get(0);
        } catch (DocEmbedder.Unavailable ex) {
            metrics.fallback("unavailable");
            return Optional.empty();
        }
        long embedded = System.nanoTime();
        metrics.latency("embed", embedded - start);
        List<DocChunkStore.Candidate> chunks = store.candidates(projectId, accountId, query);
        long read = System.nanoTime();
        metrics.latency("read", read - embedded);
        Map<UUID, ScoredMatch> best = new LinkedHashMap<>();
        for (DocChunkStore.Candidate chunk : chunks) {
            float score = DocVectors.cosine(question, chunk.vector());
            ScoredMatch known = best.get(chunk.pageId());
            if (score >= MIN_SCORE && (known == null || score > known.score)) {
                best.put(chunk.pageId(),
                        new ScoredMatch(new Match(chunk.pageId(), chunk.path(), chunk.anchor()), score));
            }
        }
        List<Match> ranked = best.values().stream().sorted(Comparator.comparingDouble((ScoredMatch m) -> -m.score))
                .limit(limit).map(m -> m.match).toList();
        metrics.latency("scan", System.nanoTime() - read);
        return Optional.of(ranked);
    }

    private record ScoredMatch(Match match, float score) {
    }
}
