package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.EpicCheckpoints;
import com.javadaba.contexts.officium.domain.EpicUnit;
import com.javadaba.contexts.officium.domain.Phase;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * card://JAVA-2314: an epic's completed checkpoints are reviewed while its sweep goes on. The review is a unit of its
 * own, keyed {@code <EPIC>@review} ({@link EpicUnit#reviewKey}), offered to a machine that does not hold the epic, so
 * the session that built a checkpoint never reviews it (I2) and a review never waits for the last checkpoint.
 */
final class InFlightReviews {

    private InFlightReviews() {
    }

    /**
     * The first open epic whose Review checkpoints a session can take now: its review key is not leased
     * ({@code heldKeys}) and none of those checkpoints is held ({@code working}). The epic itself is held by its live
     * sweep, which is the point: the sweep's session never reviews, another one does (I2).
     */
    static Optional<EpicUnit> offer(EpicSweeps.Snapshot snapshot, Set<UUID> working, Set<String> heldKeys) {
        return snapshot.cards().stream()
                .filter(card -> card.category() == Category.EPIC && !card.status().closed())
                .filter(epic -> !heldKeys.contains(EpicUnit.reviewKey(epic.key())))
                .map(epic -> of(snapshot, epic)).flatMap(Optional::stream)
                .filter(unit -> unit.checkpoints().stream().noneMatch(c -> working.contains(c.card().id())))
                .findFirst();
    }

    /** The in-flight review of {@code epic}, empty while no checkpoint waits for a reviewer or the sweep is over. */
    static Optional<EpicUnit> of(EpicSweeps.Snapshot snapshot, Card epic) {
        return EpicUnit.inFlightReview(epic,
                EpicCheckpoints.of(epic.key(), snapshot.cards(), snapshot.edges()));
    }

    /** Whether the review is a phase the loop works ({@code --phases}, empty for all). */
    static boolean inPhases(Set<Phase> phases) {
        return phases.isEmpty() || phases.contains(Phase.REVIEW);
    }

    /** The review keys among {@code keys}: units other slots lease, never cards. */
    static Set<String> keysIn(java.util.List<String> keys) {
        return keys.stream().filter(key -> EpicUnit.epicKeyOf(key).isPresent())
                .collect(java.util.stream.Collectors.toSet());
    }

    /** The unit {@code key} names: an epic's in-flight review for a review key, else as {@link EpicSweeps#unitOf}. */
    static WorkPick unit(EpicSweeps sweeps, java.util.UUID projectId, String key,
            java.util.function.Function<String, CardView> get) {
        String epicKey = EpicUnit.epicKeyOf(key).orElse(key);
        CardView card = get.apply(epicKey);
        return epicKey.equals(key) ? sweeps.unitOf(projectId, card, get) : sweeps.reviewUnit(projectId, card);
    }
}
