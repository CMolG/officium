package com.javadaba.contexts.officium.domain.ports;

/** What page subscriptions report (JAVA-814). Labels are a closed set, never page text or a person. */
public interface DocSubscriptionMetrics {

    /** A notice reached the inbox; {@code kind} is doc-updated, doc-commented or doc-mention. */
    void published(String kind);

    /** A notice was not sent; {@code reason} is one of no_access or publish_failed (the author never counts). */
    void skipped(String reason);
}
