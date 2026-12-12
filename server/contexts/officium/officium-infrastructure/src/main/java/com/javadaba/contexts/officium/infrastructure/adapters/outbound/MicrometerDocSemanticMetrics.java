package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.DocSemanticMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** JAVA-1669: the semantic search counters and the stale-pages gauge. Labels are a closed set, never text. */
@ApplicationScoped
public class MicrometerDocSemanticMetrics implements DocSemanticMetrics {

    private final MeterRegistry meters;
    private final AtomicLong stale = new AtomicLong();

    public MicrometerDocSemanticMetrics(MeterRegistry meters) {
        this.meters = meters;
        meters.gauge("officium_docs_semantic_stale_pages", stale);
    }

    @Override
    public void embedded(int sections, long tokens) {
        meters.counter("officium_docs_semantic_sections_embedded_total").increment(sections);
        meters.counter("officium_docs_semantic_embedding_tokens_total").increment(tokens);
    }

    @Override
    public void fallback(String reason) {
        meters.counter("officium_docs_semantic_fallback_total", "reason", reason).increment();
    }

    @Override
    public void stalePages(long count) {
        stale.set(count);
    }

    @Override
    public void latency(String leg, long nanos) {
        Timer.builder("officium_docs_semantic_query_seconds").tag("leg", leg).publishPercentileHistogram()
                .register(meters).record(nanos, TimeUnit.NANOSECONDS);
    }
}
