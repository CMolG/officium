package com.javadaba.contexts.officium.domain.ports;

import java.util.UUID;

/**
 * Where a documentation notice lands (JAVA-814): the account's ecosystem inbox. A {@code dedupeKey} replaces a
 * still-unread twin, which is how ten edits to one page leave one item.
 */
public interface DocSubscriptionInbox {

    void publish(UUID accountId, Notice notice);

    record Notice(String kind, String title, String body, String link, String dedupeKey) {
    }
}
