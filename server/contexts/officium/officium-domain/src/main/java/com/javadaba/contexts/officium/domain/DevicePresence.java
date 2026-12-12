package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * What one Officium tab of an account's device last said about itself (JAVA-1144, per tab since
 * JAVA-1148): the current state only. A device is its tabs taken together.
 */
public record DevicePresence(UUID accountId, UUID deviceId, UUID tabId, String label, boolean visible,
        boolean focused, Instant firstSeenAt, Instant lastSeenAt, Instant closedAt) {
}
