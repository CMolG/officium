package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.routing.Hysteresis;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile;
import com.javadaba.contexts.officium.domain.routing.RoutingProfile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A project's compiled routing lockfiles (card://JAVA-2608): immutable once written, each with the hysteresis state of
 * its cells for the next compile. Only the status moves, and only by a compare-and-set, so two hands promoting at once
 * cannot both win.
 */
public interface RoutingLockfileRepository {

    record Stored(RoutingLockfile lockfile, Map<String, Hysteresis.State> states, Instant createdAt) {
    }

    /** Writes a new version; false when the project already has that profile at that version. */
    boolean insert(UUID projectId, Stored stored);

    /** The project's lockfiles of {@code profile}, newest version first. */
    List<Stored> list(UUID projectId, RoutingProfile profile);

    /** Moves one lockfile's status from {@code from} to {@code to}; false when it was not in {@code from}. */
    boolean moveStatus(UUID projectId, RoutingProfile profile, RoutingLockfile.SemVer version,
            RoutingLockfile.Status from, RoutingLockfile.Status to);
}
