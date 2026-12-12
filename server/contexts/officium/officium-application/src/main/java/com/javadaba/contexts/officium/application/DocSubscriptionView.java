package com.javadaba.contexts.officium.application;

import java.time.Instant;

/**
 * One subscription as the web draws it (JAVA-814): {@code path} is where the page or collection sits now, so it
 * follows a move; {@code reason} says how it began (manual, mention, reply, comment).
 */
public record DocSubscriptionView(String kind, String path, String name, String reason, Instant createdAt) {
}
