package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.SpendCapSettings;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * A project's spend caps and a card's own cap override (card://JAVA-2157). No settings row reads as
 * {@link SpendCapSettings#OFF}, version 0, so a project that never set one runs exactly as before.
 */
public interface SpendCapRepository {

    Optional<Stored> settings(UUID projectId);

    /** @return {@code false} when the stored version is not {@code expectedVersion}. */
    boolean saveSettingsIfVersion(UUID projectId, SpendCapSettings settings, Actor updatedBy, int expectedVersion,
            Instant at);

    /** The card's override, in the setting's unit. */
    Optional<Double> cardCap(UUID cardId);

    void setCardCap(UUID cardId, double amount, Actor setBy, Instant at);

    record Stored(SpendCapSettings settings, int version, Instant updatedAt, Actor updatedBy) {
    }
}
