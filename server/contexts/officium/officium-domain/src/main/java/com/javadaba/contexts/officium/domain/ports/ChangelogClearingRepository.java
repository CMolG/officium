package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** A project opt-in for changelog clearing (JAVA-2212): one row per project, replaced under its version. */
public interface ChangelogClearingRepository {

    Optional<Stored> find(UUID projectId);

    /** Version 0 inserts; any other version updates only that version. False when another write won. */
    boolean saveIfVersion(UUID projectId, boolean enabled, Actor updatedBy, int expectedVersion, Instant at);

    record Stored(boolean enabled, int version, Instant updatedAt) {
    }
}
