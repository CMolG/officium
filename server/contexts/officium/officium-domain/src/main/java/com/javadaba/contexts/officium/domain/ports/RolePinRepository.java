package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Phase;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The role version a card is worked under (card://JAVA-405, ADR 0018): one pin per (card, phase, role), taken at the
 * first {@code roles.get} that names the card. A pin stores a version, never content. The pins of the phase a card
 * leaves are released by the move itself ({@link CardRepository#moveIfVersion}), in its transaction.
 */
public interface RolePinRepository {

    /** {@code source} is where the version came from: {@code catalog}, or {@code harness} when the project pins it. */
    record Pin(UUID cardId, Phase phase, String roleId, int version, String source, Instant pinnedAt,
            UUID pinnedByAccount) {
    }

    Optional<Pin> find(UUID cardId, Phase phase, String roleId);

    /** Stores {@code pin} unless the card already has one for its phase and role; the pin that stands is returned. */
    Pin insertIfAbsent(Pin pin);

    /** The card's pins, by phase then role. */
    List<Pin> listByCard(UUID cardId);
}
