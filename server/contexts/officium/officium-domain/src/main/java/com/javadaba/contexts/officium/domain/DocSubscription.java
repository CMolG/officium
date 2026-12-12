package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.DocStars.Target;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * A person's subscription to a page or a collection (JAVA-814). It holds an id, never a path, so a move or a
 * rename keeps it, and its {@link Target} can grow a card kind later without touching the rows that exist.
 * {@code reason} says how it came to be, so an automatic one reads honestly.
 */
public record DocSubscription(UUID projectId, UUID accountId, Target target, Reason reason, Instant createdAt) {

    public enum Reason {
        MANUAL, MENTION, REPLY, COMMENT;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Reason fromWire(String value) {
            return valueOf(value.toUpperCase(Locale.ROOT));
        }
    }
}
