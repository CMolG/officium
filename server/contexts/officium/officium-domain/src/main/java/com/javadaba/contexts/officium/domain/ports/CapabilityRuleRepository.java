package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.CapabilityRule;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CapabilityRuleRepository {
    Optional<Stored> find(UUID projectId);
    boolean saveIfVersion(UUID projectId, List<CapabilityRule> rules, Actor actor, int expectedVersion, Instant at);
    void hold(UUID projectId, UUID cardId, String phase);
    List<Hold> holds(UUID projectId);
    record Stored(List<CapabilityRule> rules, int version, Instant updatedAt) {
    }
    record Hold(UUID cardId, String phase) {
    }
}
