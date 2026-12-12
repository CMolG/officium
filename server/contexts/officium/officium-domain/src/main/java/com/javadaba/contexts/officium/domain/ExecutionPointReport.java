package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;

/**
 * The phase runs of a period grouped by one dimension of their execution point (card://JAVA-2193): how many runs,
 * over how many cards, how many ran on another model or effort than configured, and how the reviews of each group
 * fared. A run recorded before the point existed has no value on a dimension and is kept under {@link #UNKNOWN},
 * never dropped. Pure: the caller loads, this counts.
 */
public final class ExecutionPointReport {

    public static final String UNKNOWN = "unknown";

    /**
     * The reviews laid on the run that built the card (its last agent action-phase run before the review) or on the
     * one that reviewed it (card://JAVA-2844): provider, model, effort and profile of that run, {@code unknown} when
     * there is none. These two count reviews, not phase runs.
     */
    private static final String BUILDER = "builder";
    private static final String REVIEWER = "reviewer";

    private static final Map<String, Function<PhaseRun, String>> DIMENSIONS = new LinkedHashMap<>();

    static {
        DIMENSIONS.put("point", PhaseRun::pointId);
        DIMENSIONS.put("profile", run -> run.profileId() == null ? ProfileTally.DEFAULTS : run.profileId());
        DIMENSIONS.put("category", run -> run.category() == null ? null : run.category().wire());
        DIMENSIONS.put("phase", run -> run.from().name().toLowerCase(java.util.Locale.ROOT));
        DIMENSIONS.put("role", PhaseRun::role);
        DIMENSIONS.put("model", PhaseRun::model);
        DIMENSIONS.put("effort", PhaseRun::effort);
        DIMENSIONS.put("mods", PhaseRun::mods);
        DIMENSIONS.put("toolTier", PhaseRun::toolTier);
        DIMENSIONS.put("workflow", PhaseRun::workflowRef);
        DIMENSIONS.put("harness", PhaseRun::harnessRevision);
        DIMENSIONS.put("release", PhaseRun::officiumRelease);
        DIMENSIONS.put(BUILDER, ExecutionPointReport::label);
        DIMENSIONS.put(REVIEWER, ExecutionPointReport::label);
    }

    /** {@code fields}: for the point group, the whole configuration read off its first run; else just the dimension. */
    public record Group(String key, Map<String, String> fields, int runs, int cards, int mismatches,
            int executedUnknown, int reviewed, int firstTime, int firstTimePass) {
    }

    public record View(String groupBy, List<Group> groups) {
    }

    private static final class Acc {
        PhaseRun first;
        int runs;
        int mismatches;
        int unknown;
        int reviewed;
        int firstTime;
        int firstTimePass;
        final Set<UUID> cards = new HashSet<>();
        final Set<UUID> runIds = new HashSet<>();
    }

    private ExecutionPointReport() {
    }

    public static Set<String> dimensions() {
        return DIMENSIONS.keySet();
    }

    public static View of(ProfileTally.Input in, String groupBy) {
        Function<PhaseRun, String> dimension = DIMENSIONS.get(groupBy);
        if (dimension == null) {
            throw OfficiumException.badRequest("invalid_group_by",
                    "groupBy is one of " + DIMENSIONS.keySet() + " or assignment");
        }
        Map<String, Acc> groups = new TreeMap<>();
        Map<UUID, List<PhaseRun>> byCard = new HashMap<>();
        in.runs().stream().sorted(Comparator.comparing(PhaseRun::at))
                .forEach(run -> byCard.computeIfAbsent(run.cardId(), k -> new java.util.ArrayList<>()).add(run));
        boolean byReview = BUILDER.equals(groupBy) || REVIEWER.equals(groupBy);
        for (PhaseRun run : in.runs()) {
            if (byReview || run.actorKind() != ActorKind.AGENT || !within(run.at(), in)) {
                continue;
            }
            Acc acc = groups.computeIfAbsent(keyOf(dimension, run), k -> new Acc());
            acc.first = acc.first == null ? run : acc.first;
            acc.runs++;
            acc.cards.add(run.cardId());
            acc.mismatches += run.executedMismatch() ? 1 : 0;
            acc.unknown += run.executedKnown() ? 0 : 1;
        }
        Set<UUID> firstReviews = ReviewThroughput.firstReviews(in.outcomes());
        in.outcomes().stream().sorted(Comparator.comparing(ReviewOutcome::at)).forEach(outcome -> {
            Optional<PhaseRun> run = byReview
                    ? reviewRun(BUILDER.equals(groupBy), byCard, outcome)
                    : ProfileTally.attribution(byCard, outcome.cardId(), outcome.at());
            if ((run.isEmpty() && !byReview) || !within(outcome.at(), in)) {
                return;
            }
            Acc acc = groups.computeIfAbsent(run.map(r -> keyOf(dimension, r)).orElse(UNKNOWN), k -> new Acc());
            if (run.isPresent()) {
                acc.first = acc.first == null ? run.get() : acc.first;
                if (byReview) {
                    acc.runs += acc.runIds.add(run.get().id()) ? 1 : 0;
                    acc.cards.add(outcome.cardId());
                }
            }
            acc.reviewed++;
            if (firstReviews.contains(outcome.id())) {
                acc.firstTime++;
                acc.firstTimePass += outcome.verdict() == ReviewOutcome.Verdict.APPROVED ? 1 : 0;
            }
        });
        return new View(groupBy, groups.entrySet().stream()
                .map(e -> group(e.getKey(), groupBy, e.getValue())).toList());
    }

    private static Group group(String key, String groupBy, Acc acc) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (BUILDER.equals(groupBy) || REVIEWER.equals(groupBy)) {
            PhaseRun run = acc.first;
            fields.put("provider", run == null ? null : run.provider());
            fields.put("model", run == null ? null : run.model());
            fields.put("effort", run == null ? null : run.effort());
            fields.put("profile", run == null ? null : profileOf(run));
        } else if ("point".equals(groupBy)) {
            PhaseRun run = acc.first;
            DIMENSIONS.forEach((name, read) -> {
                if (!"point".equals(name) && !BUILDER.equals(name) && !REVIEWER.equals(name)) {
                    fields.put(name, read.apply(run));
                }
            });
        } else {
            fields.put(groupBy, UNKNOWN.equals(key) ? null : key);
        }
        return new Group(key, fields, acc.runs, acc.cards.size(), acc.mismatches, acc.unknown, acc.reviewed,
                acc.firstTime, acc.firstTimePass);
    }

    static Optional<PhaseRun> reviewRun(boolean builder, Map<UUID, List<PhaseRun>> byCard,
            ReviewOutcome outcome) {
        return builder
                ? ProfileTally.last(byCard, outcome.cardId(), Status.DOING, outcome.at())
                : ProfileTally.exitRun(byCard, outcome);
    }

    private static String profileOf(PhaseRun run) {
        return run.profileId() == null ? ProfileTally.DEFAULTS : run.profileId();
    }

    private static String label(PhaseRun run) {
        return String.join("/", run.provider(), String.valueOf(run.model()), String.valueOf(run.effort()),
                profileOf(run));
    }

    private static String keyOf(Function<PhaseRun, String> dimension, PhaseRun run) {
        String value = dimension.apply(run);
        return value == null ? UNKNOWN : value;
    }

    private static boolean within(Instant at, ProfileTally.Input in) {
        return !at.isBefore(in.start()) && at.isBefore(in.end());
    }
}
