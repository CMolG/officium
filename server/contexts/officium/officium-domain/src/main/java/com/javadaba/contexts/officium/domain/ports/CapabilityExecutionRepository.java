package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.CapabilityExecution;

import java.util.List;
import java.util.UUID;

/** A project's capability executions (JAVA-1839), newest first. */
public interface CapabilityExecutionRepository {

    /** A single structured row must match every field, independent of list pagination. */
    default boolean hasSucceeded(UUID projectId, UUID cardId, String phase, String capability) {
        throw new UnsupportedOperationException("CapabilityExecutionRepository.hasSucceeded");
    }

    record Proof(UUID cardId, String phase, String capability) {
    }

    default java.util.Set<Proof> succeeded(UUID projectId, java.util.Set<UUID> cardIds) {
        throw new UnsupportedOperationException("CapabilityExecutionRepository.succeeded");
    }

    void insert(CapabilityExecution execution);

    /** The project's executions, or one card's when {@code cardId} is given. */
    List<CapabilityExecution> list(UUID projectId, UUID cardId, int limit);
}
