package com.javadaba.contexts.officium.infrastructure.adapters.inbound;

import com.javadaba.contexts.officium.application.DocChunkIndexer;
import com.javadaba.platform.scheduling.Cadence;
import com.javadaba.platform.scheduling.ScheduledRuns;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.time.Duration;

/**
 * Chunks and embeds the pages whose chunks are behind their version, every five minutes (JAVA-1669). The indexer
 * itself is off unless {@code officium.docs.semantic.enabled}, so with the flag off a run costs one config read.
 */
@ApplicationScoped
public class DocChunkSweep {

    private static final Logger LOG = Logger.getLogger(DocChunkSweep.class);
    private static final Cadence EVERY_FIVE_MINUTES = Cadence.every(Duration.ofMinutes(5));

    private final DocChunkIndexer indexer;
    private final ScheduledRuns runs;

    public DocChunkSweep(DocChunkIndexer indexer, ScheduledRuns runs) {
        this.indexer = indexer;
        this.runs = runs;
    }

    @Scheduled(identity = "officium-doc-chunks", every = "5m", delayed = "2m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void sweep() {
        runs.run("officium-doc-chunks", EVERY_FIVE_MINUTES, this::index);
    }

    private void index() {
        int chunked = indexer.run();
        if (chunked > 0) {
            LOG.debugf("officium doc-chunks sweep: %d page(s) chunked", chunked);
        }
    }
}
