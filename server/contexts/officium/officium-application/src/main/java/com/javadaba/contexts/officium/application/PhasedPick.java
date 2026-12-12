package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.EpicUnit;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.Status;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * {@link AgentWorkService#pick} for a loop restricted to some phases ({@code /autoloop --phases}, card://JAVA-1890):
 * the next unit in one of them. Without it the server handed a review-only loop a Refine card, which the session
 * could only release: a launch spent on nothing, the flow simulation's finding. A unit in another phase is passed by
 * leaving out its cards of that phase, never its epic, since an epic left out passes with ALL its cards and would
 * hide the ones in a phase the loop does work.
 *
 * <p>card://JAVA-2181: the walk alone, a full pick per unit passed, outlived the gateway on a real board, where a
 * refine-only loop passed dozens of Review and To do units before a Refine card. The ranking is first bounded to the
 * statuses the phases can be answered from ({@link #statuses}), so only the action/review split is walked.
 */
public final class PhasedPick {

    /** How many units of other phases a pick passes over before it answers nothing. */
    static final int MAX_PASSED = 64;

    private PhasedPick() {
    }

    /** The loop's phases by the names {@code --phases} takes ({@code todo} is the action phase); empty is all. */
    public static Set<Phase> parse(List<String> names) {
        Set<Phase> phases = EnumSet.noneOf(Phase.class);
        names.stream().map(String::strip).filter(name -> !name.isEmpty())
                .map(name -> "todo".equals(name) ? Phase.ACTION : Phase.fromWire(name)).forEach(phases::add);
        return phases;
    }

    public static Optional<WorkPick> pick(AgentWorkService agentWork, UUID accountId, UUID projectId,
            boolean beyondSprint, List<String> excludedKeys, Set<Phase> phases) {
        return pick(agentWork, accountId, projectId, beyondSprint, excludedKeys, phases, unit -> false);
    }

    /**
     * {@code leaveOut}: units the caller cannot hand out now (card://JAVA-2851, a review whose environment is down).
     * One is passed like a unit of another phase, so the next unit in rank answers instead.
     */
    public static Optional<WorkPick> pick(AgentWorkService agentWork, UUID accountId, UUID projectId,
            boolean beyondSprint, List<String> excludedKeys, Set<Phase> phases, Predicate<WorkPick> leaveOut) {
        List<String> passed = new ArrayList<>(excludedKeys);
        Set<Status> statuses = statuses(phases);
        // card://JAVA-2666: the excluded keys are resolved once; a unit passed adds the ids it already carries.
        Set<UUID> passedIds = agentWork.idsOf(projectId, passed);
        for (int asks = 0; asks <= MAX_PASSED; asks++) {
            Optional<WorkPick> pick = agentWork.pick(accountId, projectId, beyondSprint, passed, passedIds, statuses,
                    phases);
            if (pick.isEmpty()
                    || (phases.isEmpty() || phases.contains(phaseOf(pick.get()))) && !leaveOut.test(pick.get())) {
                return pick;
            }
            passed.addAll(cardsOfTheUnit(pick.get()));
            passedIds.addAll(idsOfTheUnit(pick.get()));
        }
        return Optional.empty();
    }

    /** The ids of {@link #cardsOfTheUnit}, read off the unit itself. */
    private static Set<UUID> idsOfTheUnit(WorkPick pick) {
        Set<String> keys = Set.copyOf(cardsOfTheUnit(pick));
        Set<UUID> ids = new HashSet<>();
        if (keys.contains(pick.card().key())) {
            ids.add(pick.card().id());
        }
        if (pick.sweep() != null) {
            pick.sweep().checkpoints().stream().filter(c -> keys.contains(c.key())).forEach(c -> ids.add(c.id()));
        }
        return ids;
    }

    /**
     * The statuses a unit in one of {@code phases} is ranked from, empty for all. A Refine or Ready card is a unit of
     * its own in its own phase; a To do or Review card may stand for its epic's sweep, whose phase is action or review
     * whichever of the two the card is in, so either phase ranks both and {@link #pick} tells them apart. card://JAVA-2674:
     * a Doing card with no holder is action work, and a Deploy card already in main is the Deploy phase's: closing it.
     */
    static Set<Status> statuses(Set<Phase> phases) {
        return statuses(phases, true);
    }

    /**
     * card://JAVA-2666: outside epic mode no card stands for a sweep, so each phase ranks from its own status only. A
     * review-only pick that also ranked To do passed every To do card ahead of the first Review one, a full pick each,
     * and gave up after {@link #MAX_PASSED}: on 2026-11-25 every review pick answered 504.
     */
    static Set<Status> statuses(Set<Phase> phases, boolean epicMode) {
        Set<Status> statuses = EnumSet.noneOf(Status.class);
        if (phases.contains(Phase.REFINE)) {
            statuses.add(Status.REFINE);
        }
        if (phases.contains(Phase.READY)) {
            statuses.add(Status.READY);
        }
        if (epicMode && (phases.contains(Phase.ACTION) || phases.contains(Phase.REVIEW))) {
            statuses.addAll(List.of(Status.TODO, Status.REVIEW));
        }
        if (!epicMode && phases.contains(Phase.ACTION)) {
            statuses.add(Status.TODO);
        }
        if (!epicMode && phases.contains(Phase.REVIEW)) {
            statuses.add(Status.REVIEW);
        }
        if (phases.contains(Phase.ACTION)) {
            statuses.add(Status.DOING);
        }
        if (phases.contains(Phase.DEPLOY)) {
            statuses.add(Status.DEPLOY);
        }
        return statuses;
    }

    /** The phase a unit is worked in: its sweep's, or its card's. */
    static Phase phaseOf(WorkPick pick) {
        return pick.sweep() != null
                ? Phase.fromWire(pick.sweep().phase())
                : Phase.of(Status.fromWire(pick.card().status())).orElseThrow();
    }

    /**
     * What passing a unit leaves out: its card, or every card that ranks as its epic ({@link EpicUnit}: an {@code ai}
     * checkpoint, no spike, in action or review), so no card of it answers the same epic again. Its Refine cards, its
     * spikes and its Ready cards are units of their own and stay.
     */
    private static List<String> cardsOfTheUnit(WorkPick pick) {
        if (pick.sweep() == null) {
            return List.of(pick.card().key());
        }
        List<String> keys = pick.sweep().checkpoints().stream()
                .filter(c -> Executor.AI.wire().equals(c.executor()) && !Category.SPIKE.wire().equals(c.category()))
                .filter(c -> Phase.of(Status.fromWire(c.status()))
                        .filter(p -> p == Phase.ACTION || p == Phase.REVIEW).isPresent())
                .map(CheckpointView::key).toList();
        return keys.isEmpty() ? List.of(pick.card().key()) : keys;
    }
}
