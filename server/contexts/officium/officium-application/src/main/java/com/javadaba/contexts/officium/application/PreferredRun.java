package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.Status;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * card://JAVA-2313: the pick that keeps a session on the run it already has. Among the candidates the tracker ranks
 * equally (same priority, same phase), the first whose run is the session's own wins; a higher-priority unit is never
 * jumped, so affinity costs no priority inversion. Only the first {@link #LOOKAHEAD} candidates are read.
 *
 * <p>Within a priority and phase the tie is the board order, so a candidate that ranks ahead on board order (a
 * precedence rule's position included) may be passed for one on the session's run, up to {@link #LOOKAHEAD} deep. That
 * is intended: a run change costs a whole session start, while the cards of one priority and phase are the same urgency
 * by the tracker's own ranking. The flow simulation's table (card JAVA-2313) counts every such pass as a tie broken.
 */
public final class PreferredRun {

    static final int LOOKAHEAD = 6;

    private PreferredRun() {
    }

    /** {@code model} and {@code effort}: the session's run; either null matches anything. */
    public static Optional<WorkPick> pick(AgentWorkService agentWork, UUID accountId, UUID projectId,
            boolean beyondSprint, List<String> excludedKeys, Set<Phase> phases, String model, String effort) {
        return pick(agentWork, accountId, projectId, beyondSprint, excludedKeys, phases, model, effort, unit -> false);
    }

    /**
     * {@code leaveOut} (card://JAVA-2851): units the session cannot take now because the environment they need is
     * down ({@link EnvironmentNeeds}); one is passed like a refused key, so the next unit in rank answers.
     */
    public static Optional<WorkPick> pick(AgentWorkService agentWork, UUID accountId, UUID projectId,
            boolean beyondSprint, List<String> excludedKeys, Set<Phase> phases, String model, String effort,
            Predicate<WorkPick> leaveOut) {
        if (!agentWork.epicMode(projectId)) {
            List<String> passed = new ArrayList<>(excludedKeys);
            for (int asks = 0; asks <= PhasedPick.MAX_PASSED; asks++) {
                Optional<WorkPick> answer = cardMode(agentWork, accountId, projectId, beyondSprint, passed, phases,
                        model, effort);
                if (answer.isEmpty() || !leaveOut.test(answer.get())) {
                    return answer;
                }
                passed.add(answer.get().card().key());
            }
            return Optional.empty();
        }
        Optional<WorkPick> best = PhasedPick.pick(agentWork, accountId, projectId, beyondSprint, excludedKeys, phases,
                leaveOut);
        if (best.isEmpty() || (model == null && effort == null) || matches(best.get(), model, effort)) {
            return best;
        }
        List<String> passed = new ArrayList<>(excludedKeys);
        passed.add(best.get().card().key());
        for (int i = 0; i < LOOKAHEAD; i++) {
            Optional<WorkPick> next = PhasedPick.pick(agentWork, accountId, projectId, beyondSprint, passed, phases,
                    leaveOut);
            if (next.isEmpty() || !sameRank(best.get(), next.get())) {
                return best;
            }
            if (matches(next.get(), model, effort)) {
                return next;
            }
            passed.add(next.get().card().key());
        }
        return best;
    }

    /**
     * card://JAVA-2668: outside epic mode a unit is one card, so the session's fixed inputs (the working set, the
     * answered requests) are read once and the tie group is ranked in ONE read of {@link #LOOKAHEAD} + 1 cards, with one
     * batched view. On the real port that costs a plain pick's statements (the ranking, one read of the group's cards,
     * one of its Review cards' send-backs) whatever the group's size, plus the batched view build: the cost of a plain
     * pick, not of seven. The port's reads are pinned by {@code ReviewReworkPickerReadsTest} and
     * {@code JdbcNextCardReadsTest}. {@link #sameRank} cuts the group, so a higher priority is never jumped.
     */
    private static Optional<WorkPick> cardMode(AgentWorkService agentWork, UUID accountId, UUID projectId,
            boolean beyondSprint, List<String> excludedKeys, Set<Phase> phases, String model, String effort) {
        Set<UUID> skip = agentWork.working(accountId, projectId, excludedKeys);
        Optional<WorkPick> answered = answeredInPhases(agentWork, accountId, projectId, skip, phases);
        if (answered.isPresent()) {
            return answered;
        }
        Set<Status> own = PhasedPick.statuses(phases, false);
        int limit = model == null && effort == null ? 1 : LOOKAHEAD + 1;
        List<CardView> ranked = agentWork.ties(accountId, projectId, skip, false, own, limit);
        if (ranked.isEmpty() && beyondSprint) {
            ranked = agentWork.ties(accountId, projectId, skip, true, own, limit);
        }
        if (ranked.isEmpty()) {
            return Optional.empty();
        }
        WorkPick best = WorkPick.alone(ranked.get(0));
        return ranked.stream().map(WorkPick::alone).takeWhile(tie -> sameRank(best, tie))
                .filter(tie -> matches(tie, model, effort)).findFirst().or(() -> Optional.of(best));
    }

    /**
     * As {@link PhasedPick} does: an answered card outside the requested phases is passed on, and the next answered card
     * is asked for, so one parked in another phase never hides a later one that is in the loop's phases.
     */
    private static Optional<WorkPick> answeredInPhases(AgentWorkService agentWork, UUID accountId, UUID projectId,
            Set<UUID> skip, Set<Phase> phases) {
        Set<UUID> passed = new HashSet<>(skip);
        Optional<CardView> answered = agentWork.answered(accountId, projectId, passed);
        while (answered.isPresent()) {
            WorkPick pick = WorkPick.alone(answered.get());
            if (phases.isEmpty() || phases.contains(PhasedPick.phaseOf(pick))) {
                return Optional.of(pick);
            }
            passed.add(answered.get().id());
            answered = agentWork.answered(accountId, projectId, passed);
        }
        return Optional.empty();
    }

    private static boolean sameRank(WorkPick first, WorkPick other) {
        return first.card().priority().equals(other.card().priority())
                && PhasedPick.phaseOf(first) == PhasedPick.phaseOf(other);
    }

    private static boolean matches(WorkPick pick, String model, String effort) {
        Map<String, String> run = pick.sweep() != null && pick.sweep().runConfig() != null
                ? pick.sweep().runConfig()
                : pick.card().runConfig() == null ? Map.of() : pick.card().runConfig();
        return (model == null || model.equals(run.get("model")))
                && (effort == null || effort.equals(run.get("effort")));
    }
}
