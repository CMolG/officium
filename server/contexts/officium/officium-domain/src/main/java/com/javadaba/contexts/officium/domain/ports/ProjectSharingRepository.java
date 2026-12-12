package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Whether a project shows who works its cards to its viewers (JAVA-1929), replaced under a version; no row is version 0, shown. */
public interface ProjectSharingRepository {

    Optional<Stored> find(UUID projectId);

    /** @return {@code false} when the stored version is not {@code expectedVersion}. */
    boolean saveIfVersion(UUID projectId, boolean showWho, Actor updatedBy, int expectedVersion, Instant at);

    record Stored(boolean showWho, int version, Instant updatedAt, Actor updatedBy) {
    }
}
