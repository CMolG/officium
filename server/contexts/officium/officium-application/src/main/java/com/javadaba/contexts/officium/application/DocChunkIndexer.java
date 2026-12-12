package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocChunker;
import com.javadaba.contexts.officium.domain.ports.DocChunkStore;
import com.javadaba.contexts.officium.domain.ports.DocEmbedder;
import com.javadaba.contexts.officium.domain.ports.DocSemanticMetrics;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chunks and embeds the pages whose chunks are not at their present version (JAVA-1669): the backfill after the
 * flag turns on and the net for pages written since. Off by default; stops for the day at the token budget,
 * and a provider failure ends the batch quietly, to be retried by the next run. A section whose text did not
 * change keeps its stored vector, so an edit embeds only what it touched; an unpublished page keeps no sections.
 */
@ApplicationScoped
public class DocChunkIndexer {

    static final int BATCH = 20;

    private final boolean enabled;
    private final long dailyTokens;
    private final DocChunkStore store;
    private final DocEmbedder embedder;
    private final Clock clock;
    private final DocSemanticMetrics metrics;

    @Inject
    public DocChunkIndexer(
            @ConfigProperty(name = "officium.docs.semantic.enabled", defaultValue = "false") boolean enabled,
            @ConfigProperty(name = "officium.docs.semantic.daily-token-budget", defaultValue = "2000000") long dailyTokens,
            DocChunkStore store, DocEmbedder embedder, DocSemanticMetrics metrics) {
        this(enabled, dailyTokens, store, embedder, Clock.systemUTC(), metrics);
    }

    public DocChunkIndexer(boolean enabled, long dailyTokens, DocChunkStore store, DocEmbedder embedder, Clock clock) {
        this(enabled, dailyTokens, store, embedder, clock, DocSemanticMetrics.NONE);
    }

    public DocChunkIndexer(boolean enabled, long dailyTokens, DocChunkStore store, DocEmbedder embedder, Clock clock,
            DocSemanticMetrics metrics) {
        this.enabled = enabled;
        this.dailyTokens = dailyTokens;
        this.store = store;
        this.embedder = embedder;
        this.clock = clock;
        this.metrics = metrics;
    }

    /** One batch; returns how many pages it chunked. */
    public int run() {
        if (!enabled || !embedder.available()) {
            return 0;
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        int chunked = 0;
        for (DocChunkStore.Unchunked page : store.unchunked(BATCH)) {
            if (store.tokensOn(today) >= dailyTokens) {
                break;
            }
            try {
                chunked += index(page, today) ? 1 : 0;
            } catch (DocEmbedder.Unavailable ex) {
                break;
            }
        }
        metrics.stalePages(store.unchunkedCount());
        return chunked;
    }

    private boolean index(DocChunkStore.Unchunked page, LocalDate today) {
        List<DocChunker.Chunk> chunks = page.published() ? DocChunker.split(page.body()) : List.of();
        Map<String, float[]> vectors = new HashMap<>(chunks.isEmpty() ? Map.of() : store.vectorsOf(page.id()));
        List<DocChunker.Chunk> fresh = chunks.stream().filter(chunk -> !vectors.containsKey(key(chunk))).toList();
        if (!fresh.isEmpty()) {
            DocEmbedder.Embedded embedded = embedder.embed(fresh.stream()
                    .map(chunk -> chunk.heading().isEmpty() ? chunk.text() : chunk.heading() + "\n" + chunk.text())
                    .toList());
            store.addTokens(today, embedded.tokens());
            metrics.embedded(fresh.size(), embedded.tokens());
            for (int i = 0; i < fresh.size(); i++) {
                vectors.put(key(fresh.get(i)), embedded.vectors().get(i));
            }
        }
        List<DocChunkStore.Stored> stored = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            DocChunker.Chunk chunk = chunks.get(i);
            stored.add(new DocChunkStore.Stored(i, chunk.heading(), chunk.anchor(), chunk.text(),
                    vectors.get(key(chunk))));
        }
        return store.replace(page.id(), page.projectId(), page.version(), stored);
    }

    private static String key(DocChunker.Chunk chunk) {
        return DocChunkStore.key(chunk.heading(), chunk.text());
    }
}
