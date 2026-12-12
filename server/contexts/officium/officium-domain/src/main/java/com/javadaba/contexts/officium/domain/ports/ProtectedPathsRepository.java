package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.PathHold;
import com.javadaba.contexts.officium.domain.ProtectedPaths;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A project's protected paths, the holds they open and the allowances a person gave (card://JAVA-2159). No settings
 * row reads as {@link ProtectedPaths#OFF}, version 0, so a project that never set one runs exactly as before.
 */
public interface ProtectedPathsRepository {

    Optional<Stored> settings(UUID projectId);

    /** @return {@code false} when the stored version is not {@code expectedVersion}. */
    boolean saveIfVersion(UUID projectId, ProtectedPaths paths, Actor updatedBy, int expectedVersion, Instant at);

    /** {@code false} when the card already holds an open hold (nothing is written). */
    boolean insertHold(PathHold hold);

    Optional<PathHold> openHold(UUID cardId);

    /** Stores the answer; {@code false} when the hold was answered already. */
    boolean saveAnswer(PathHold answered);

    /** The paths a person allowed on this card. */
    Set<String> allowed(UUID cardId);

    void allow(UUID cardId, List<String> paths, Actor by, Instant at);

    /** The project's holds that began in the period, newest first. */
    List<PathHold> between(UUID projectId, Instant from, Instant to);

    record Stored(ProtectedPaths paths, int version, Instant updatedAt, Actor updatedBy) {
    }
}
