package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.WakeReasons;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** A project's wake reasons (JAVA-1831), replaced under their version; no row is version 0 and an empty list. */
public interface WakeReasonsRepository {

    Optional<Stored> find(UUID projectId);

    /** @return {@code false} when the stored version is not {@code expectedVersion}. */
    boolean saveIfVersion(UUID projectId, WakeReasons.Listing list, Actor updatedBy, int expectedVersion,
            Instant at);

    record Stored(WakeReasons.Listing list, int version, Instant updatedAt, Actor updatedBy) {
    }
}
