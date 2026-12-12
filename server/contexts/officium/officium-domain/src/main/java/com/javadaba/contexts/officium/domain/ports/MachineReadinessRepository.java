package com.javadaba.contexts.officium.domain.ports;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The capabilities each machine last reported ready on its heartbeat (JAVA-1839), by account and machine. */
public interface MachineReadinessRepository {

    /** Replaces what the machine reported; an empty set is a report of nothing ready. */
    void record(UUID accountId, String machine, Set<String> ready, Instant at);

    /** What the machine last reported; empty when it never did, which filters nothing. */
    Optional<Set<String>> find(UUID accountId, String machine);
}
