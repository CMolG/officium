package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardTimeEntry;
import com.javadaba.contexts.officium.domain.PhaseRun;
import com.javadaba.contexts.officium.domain.ProfileTally;
import com.javadaba.contexts.officium.domain.ReviewOutcome;
import com.javadaba.contexts.officium.domain.ReviewReturn;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What {@link ProfileTally} reads for one period (card://JAVA-1527), bounded by it: the review exits inside the
 * period, then the whole review history and the phase runs of only the cards the period touched (an exit, a
 * send-back, an escaped defect or time), so a project's history is never read whole on every metrics call. The
 * escaped defects are read whole: one row per corrective card, and a later one still takes a delivery's "clean".
 */
final class ProfileInputs {

    /** The most runs of one period {@link #withPeriodRuns} reads: a safety bound, a project does far fewer. */
    private static final int PERIOD_RUNS = 20_000;

    private ProfileInputs() {
    }

    /**
     * The same input plus every phase run the project recorded in the period (card://JAVA-2193), reviewed or not: an
     * execution point profile covers the runs, not only the ones a review reached. The history behind a review stays.
     */
    static ProfileTally.Input withPeriodRuns(ProfileTally.Input in, QualityLedger quality, UUID projectId) {
        Map<UUID, PhaseRun> merged = new LinkedHashMap<>();
        in.runs().forEach(run -> merged.put(run.id(), run));
        quality.phaseRuns().listByProjectBetween(projectId, in.start().minusNanos(1), in.end(), PERIOD_RUNS)
                .forEach(run -> merged.putIfAbsent(run.id(), run));
        return new ProfileTally.Input(in.cards(), List.copyOf(merged.values()), in.outcomes(), in.returns(),
                in.defects(), in.time(), in.start(), in.end(), in.tokenCards());
    }

    /**
     * The same input plus the whole review history and phase runs of the origin cards of the period's escaped defects
     * (card://JAVA-2964): the approval an escape is laid on may predate the period. Read only for {@code assignment}.
     */
    static ProfileTally.Input withDefectHistory(ProfileTally.Input in, QualityLedger quality) {
        Set<UUID> origins = new HashSet<>();
        in.defects().stream().filter(d -> !d.at().isBefore(in.start()) && d.at().isBefore(in.end()))
                .forEach(d -> origins.add(d.originCardId()));
        Set<UUID> known = new HashSet<>();
        in.outcomes().forEach(o -> known.add(o.cardId()));
        origins.removeAll(known);
        if (origins.isEmpty()) {
            return in;
        }
        List<ReviewOutcome> outcomes = new java.util.ArrayList<>(in.outcomes());
        quality.reviewOutcomes().listByCards(origins).values().forEach(outcomes::addAll);
        Map<UUID, PhaseRun> runs = new LinkedHashMap<>();
        in.runs().forEach(run -> runs.put(run.id(), run));
        quality.phaseRuns().listByCards(origins).forEach(run -> runs.putIfAbsent(run.id(), run));
        return new ProfileTally.Input(in.cards(), List.copyOf(runs.values()), outcomes, in.returns(), in.defects(),
                in.time(), in.start(), in.end(), in.tokenCards());
    }

    static ProfileTally.Input of(QualityLedger quality, UUID projectId, Map<UUID, Card> byId,
            List<ReviewReturn> returns, List<CardTimeEntry> time, Instant start, Instant end, Set<UUID> tokenCards) {
        List<ReviewOutcome> inPeriod = quality.reviewOutcomes().listByProjectBetween(projectId, start, end);
        var defects = quality.escapedDefects().listByProject(projectId);
        Set<UUID> reviewed = new HashSet<>();
        inPeriod.forEach(outcome -> reviewed.add(outcome.cardId()));
        Set<UUID> touched = new HashSet<>(reviewed);
        returns.stream().filter(r -> !r.at().isBefore(start) && r.at().isBefore(end))
                .forEach(r -> touched.add(r.cardId()));
        defects.stream().filter(d -> !d.at().isBefore(start) && d.at().isBefore(end))
                .forEach(d -> touched.add(d.originCardId()));
        time.forEach(entry -> touched.add(entry.cardId()));
        List<ReviewOutcome> outcomes = quality.reviewOutcomes().listByCards(reviewed).values().stream()
                .flatMap(List::stream).toList();
        return new ProfileTally.Input(byId, quality.phaseRuns().listByCards(touched), outcomes, returns, defects, time,
                start, end, tokenCards);
    }
}
