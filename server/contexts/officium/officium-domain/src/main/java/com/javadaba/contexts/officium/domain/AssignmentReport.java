package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Each review of a period keyed by the pair that produced it (card://JAVA-2964): the run that built the card and the
 * run that reviewed it, read with the rule {@code groupBy: builder} and {@code groupBy: reviewer} use. Beside the
 * reviews each pair carries what it approved, the loop agent hours and USD attributed to it, its rounds and the
 * defects that escaped its approvals. Every item lands in exactly one pair, so each count summed over all pairs
 * ({@code unknown} included) equals the project-wide figure. Pure: the caller loads, this counts.
 */
public final class AssignmentReport {

    public static final String UNKNOWN = ExecutionPointReport.UNKNOWN;

    private static final String[] ROUNDS = {"1", "2", "3+"};

    public record View(List<Group> groups) {
    }

    /** {@code hoursShare}: the agent hours with recorded tokens over all its agent hours, null over zero. */
    public record Coverage(double agentHours, double agentHoursWithTokens, Double hoursShare) {
    }

    public record Group(String key, String builderProvider, String builderModel, String reviewerProvider,
            String reviewerModel, int reviews, int firstTime, int firstTimePass, Double firstTimePassRate,
            int approvals, double loopAgentHours, Double approvalsPerSlotHour, List<ReviewThroughput.Round> rounds,
            Double usd, int unpricedRows, List<String> unpricedModels, Coverage tokenCoverage, int escapedDefects) {
    }

    private record Pair(String key, String builderProvider, String builderModel, String reviewerProvider,
            String reviewerModel) {
        static final Pair NONE = new Pair(UNKNOWN, null, null, null, null);
    }

    private static final class Acc {
        final Pair pair;
        int reviews;
        int firstTime;
        int firstTimePass;
        int approvals;
        int escapes;
        double loopHours;
        final int[][] rounds = new int[ROUNDS.length][3];
        final List<CardTimeEntry> entries = new ArrayList<>();

        Acc(Pair pair) {
            this.pair = pair;
        }
    }

    private AssignmentReport() {
    }

    public static View of(ProfileTally.Input in, Map<UUID, Instant> approvals, ModelPrices prices) {
        Map<UUID, List<PhaseRun>> runsByCard = new HashMap<>();
        in.runs().stream().sorted(Comparator.comparing(PhaseRun::at))
                .forEach(run -> runsByCard.computeIfAbsent(run.cardId(), k -> new ArrayList<>()).add(run));
        List<ReviewOutcome> sorted = in.outcomes().stream().sorted(Comparator.comparing(ReviewOutcome::at)).toList();
        Map<UUID, List<ReviewOutcome>> outcomesByCard = new HashMap<>();
        Map<UUID, Pair> pairs = new HashMap<>();
        for (ReviewOutcome outcome : sorted) {
            outcomesByCard.computeIfAbsent(outcome.cardId(), k -> new ArrayList<>()).add(outcome);
            pairs.put(outcome.id(), pairOf(runsByCard, outcome));
        }
        Map<String, Acc> groups = new TreeMap<>();

        Set<UUID> firstReviews = ReviewThroughput.firstReviews(in.outcomes());
        Map<UUID, Integer> reviewsSoFar = new HashMap<>();
        for (ReviewOutcome outcome : sorted) {
            int round = Math.min(reviewsSoFar.merge(outcome.cardId(), 1, Integer::sum), ROUNDS.length) - 1;
            if (!within(outcome.at(), in)) {
                continue;
            }
            Acc acc = acc(groups, pairs.get(outcome.id()));
            boolean approved = outcome.verdict() == ReviewOutcome.Verdict.APPROVED;
            acc.reviews++;
            if (firstReviews.contains(outcome.id())) {
                acc.firstTime++;
                acc.firstTimePass += approved ? 1 : 0;
            }
            acc.rounds[round][0]++;
            acc.rounds[round][approved ? 1 : 2]++;
        }
        approvals.forEach((card, at) -> {
            if (within(at, in)) {
                acc(groups, approver(outcomesByCard, pairs, card, at)).approvals++;
            }
        });
        for (CardTimeEntry entry : in.time()) {
            Instant from = entry.startedAt() != null ? entry.startedAt() : entry.createdAt();
            Acc acc = acc(groups, closingReview(outcomesByCard, pairs, entry.cardId(), from));
            acc.entries.add(entry);
            acc.loopHours += entry.source() == TimeSource.AGENT_SESSION && "loop".equals(entry.sessionKind())
                    ? entry.hours()
                    : 0;
        }
        for (EscapedDefect defect : in.defects()) {
            if (within(defect.at(), in)) {
                acc(groups, approver(outcomesByCard, pairs, defect.originCardId(), defect.at())).escapes++;
            }
        }
        return new View(groups.values().stream().map(acc -> group(acc, prices)).toList());
    }

    private static Acc acc(Map<String, Acc> groups, Pair pair) {
        return groups.computeIfAbsent(pair.key(), k -> new Acc(pair));
    }

    private static Pair pairOf(Map<UUID, List<PhaseRun>> runsByCard, ReviewOutcome outcome) {
        Optional<PhaseRun> builder = ExecutionPointReport.reviewRun(true, runsByCard, outcome);
        Optional<PhaseRun> reviewer = ExecutionPointReport.reviewRun(false, runsByCard, outcome);
        if (builder.isEmpty() || reviewer.isEmpty()) {
            return Pair.NONE;
        }
        PhaseRun b = builder.get();
        PhaseRun r = reviewer.get();
        String key = segment(b) + " -> " + segment(r);
        return new Pair(key, b.provider(), b.model(), r.provider(), r.model());
    }

    private static String segment(PhaseRun run) {
        return (run.provider() == null ? UNKNOWN : run.provider()) + "/"
                + (run.model() == null ? UNKNOWN : run.model());
    }

    /** The pair of the card's last approving review at or before {@code at}, else unknown. */
    private static Pair approver(Map<UUID, List<ReviewOutcome>> byCard, Map<UUID, Pair> pairs, UUID card,
            Instant at) {
        return byCard.getOrDefault(card, List.of()).stream()
                .filter(o -> o.verdict() == ReviewOutcome.Verdict.APPROVED && !o.at().isAfter(at))
                .reduce((a, b) -> b).map(o -> pairs.get(o.id())).orElse(Pair.NONE);
    }

    /** The pair of the card's first review at or after {@code from}, the one that closes the round, else unknown. */
    private static Pair closingReview(Map<UUID, List<ReviewOutcome>> byCard, Map<UUID, Pair> pairs, UUID card,
            Instant from) {
        if (from == null) {
            return Pair.NONE;
        }
        return byCard.getOrDefault(card, List.of()).stream().filter(o -> !o.at().isBefore(from)).findFirst()
                .map(o -> pairs.get(o.id())).orElse(Pair.NONE);
    }

    private static Group group(Acc acc, ModelPrices prices) {
        UsageCost cost = UsageCost.of(acc.entries, prices);
        List<CardTimeEntry> agent = acc.entries.stream().filter(e -> e.source() != TimeSource.MANUAL).toList();
        double agentHours = agent.stream().mapToDouble(CardTimeEntry::hours).sum();
        double withTokens = agent.stream().filter(e -> e.tokens() != null).mapToDouble(CardTimeEntry::hours).sum();
        List<ReviewThroughput.Round> rounds = new ArrayList<>();
        for (int i = 0; i < ROUNDS.length; i++) {
            rounds.add(new ReviewThroughput.Round(ROUNDS[i], acc.rounds[i][0], acc.rounds[i][1], acc.rounds[i][2]));
        }
        Pair p = acc.pair;
        return new Group(p.key(), p.builderProvider(), p.builderModel(), p.reviewerProvider(), p.reviewerModel(),
                acc.reviews, acc.firstTime, acc.firstTimePass,
                acc.firstTime == 0 ? null : (double) acc.firstTimePass / acc.firstTime, acc.approvals, acc.loopHours,
                acc.loopHours == 0 ? null : Math.round(acc.approvals / acc.loopHours * 100) / 100.0, rounds,
                cost.usdOrNull(), cost.unpricedRows(), cost.unpricedModels(),
                new Coverage(agentHours, withTokens, agentHours == 0 ? null : withTokens / agentHours),
                acc.escapes);
    }

    private static boolean within(Instant at, ProfileTally.Input in) {
        return !at.isBefore(in.start()) && at.isBefore(in.end());
    }
}
