package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/** card://JAVA-1854: an alarm the context canary raised for a (project, machine, kind) key, and the card it reached. */
public record StartAlarm(UUID id, UUID projectId, String machine, String kind, Instant raisedAt,
        StartContextCanary.Alarm alarm, UUID cardId) {
}
