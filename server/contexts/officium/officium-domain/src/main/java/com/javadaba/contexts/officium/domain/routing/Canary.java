package com.javadaba.contexts.officium.domain.routing;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Exploration (card://JAVA-2608): a share of the {@code standard} profile's non-critical runs (5% by default) goes to a
 * Pareto-optimal model our runs have never tried in that cell, so it earns internal telemetry without risking the
 * work that matters. The draw is a hash of the card and its phase, the way {@code RunShuffle} draws: every read of one
 * card's phase agrees (a slot never relaunches over it), and no random number is generated (invariant 8).
 */
public record Canary(double share) {

    public static final Canary DEFAULT = new Canary(0.05);

    public Canary {
        if (!(share >= 0 && share <= 1)) {
            throw new IllegalArgumentException("a share is in [0, 1]");
        }
    }

    /**
     * The model to explore for this card and phase, or empty: only under {@code standard}, never for a critical cell,
     * and only a frontier model with no runs in the cell yet (the cheapest one, so exploration costs little).
     */
    public Optional<ModelProfile> draw(UUID card, String phase, RoutingProfile profile, boolean critical,
            Router.Route route, CellDemand cell, Calibration calibration) {
        if (profile != RoutingProfile.STANDARD || critical || route.blocked() || !(unit(card, phase) < share)) {
            return Optional.empty();
        }
        return route.frontier().stream().map(Candidate::model)
                .filter(m -> calibration.runs(cell, m) == 0)
                .filter(m -> !m.id().equals(route.primary().orElseThrow().model().id()))
                .min(Comparator.comparingDouble(cell::cost).thenComparing(ModelProfile::id));
    }

    /** A uniform number in [0, 1) from the card and the phase (SplitMix64). */
    static double unit(UUID card, String phase) {
        long z = card.getMostSignificantBits() ^ Long.rotateLeft(card.getLeastSignificantBits(), 17)
                ^ phase.hashCode() * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);
        return (z >>> 11) * 0x1.0p-53;
    }

    /** How many of {@code cards} a share draws, for the tests' sake. */
    long drawnAmong(List<UUID> cards, String phase) {
        return cards.stream().filter(c -> unit(c, phase) < share).count();
    }
}
