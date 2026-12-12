package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.javadaba.contexts.officium.domain.ports.DocSubscriptionMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.enterprise.context.ApplicationScoped;

/** JAVA-814: one counter per kind published and per reason skipped. */
@ApplicationScoped
public class MicrometerDocSubscriptionMetrics implements DocSubscriptionMetrics {

    private final MeterRegistry meters;

    public MicrometerDocSubscriptionMetrics(MeterRegistry meters) {
        this.meters = meters;
    }

    @Override
    public void published(String kind) {
        meters.counter("officium_docs_subscription_published_total", "kind", kind).increment();
    }

    @Override
    public void skipped(String reason) {
        meters.counter("officium_docs_subscription_skipped_total", "reason", reason).increment();
    }
}
