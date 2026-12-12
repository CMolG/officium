package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.AgentRun;
import com.javadaba.contexts.officium.domain.CardRequest;
import com.javadaba.contexts.officium.domain.CardRules;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.RunState;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.CardRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * "An agent is actively working on this card right now" and its live status lines (contract
 * §4.1), over {@link AgentWorkBoard}. Same access rules as any card write (editor+, not yours =
 * not found), but <strong>no {@code ActivityEntry} and no version bump</strong>: it only publishes
 * a {@code card.working} change event, and the board refetches {@link #active}.
 */
@ApplicationScoped
public class AgentWorkService {

    private final ProjectAccessGuard guard;
    private final ProjectService projects;
    private final CardService cards;
    private final ActivityPublisher activity;
    private final AgentWorkBoard board;
    final AgentRunService runs;
    private final CardRequestRepository requests;
    private final CardRepository rows;
    private final EpicSweeps sweeps;
    private final CheckpointService checkpoints;
    private final Clock clock;
    private volatile boolean restored;

    private CapabilityRules capabilityRules;

    @Inject
    public AgentWorkService(ProjectAccessGuard guard, ProjectService projects, CardService cards,
            ActivityPublisher activity, AgentRunService runs, CardRequestRepository requests, EpicSweeps sweeps,
            CheckpointService checkpoints, RunContext context, CardRepository rows, CapabilityRules capabilityRules) {
        this(guard, projects, cards, activity, runs, requests, sweeps, checkpoints, Clock.systemUTC(),
                context.board(), rows);
        this.capabilityRules = capabilityRules;
    }

    /** {@code sweeps} null: every project executes card by card. */
    public AgentWorkService(ProjectAccessGuard guard, ProjectService projects, CardService cards,
            ActivityPublisher activity, AgentRunService runs, CardRequestRepository requests, EpicSweeps sweeps,
            CheckpointService checkpoints,
            Clock clock, AgentWorkBoard board, CardRepository rows) {
        this.guard = guard;
        this.projects = projects;
        this.cards = cards;
        this.activity = activity;
        this.runs = runs;
        this.requests = requests;
        this.sweeps = sweeps;
        this.checkpoints = checkpoints;
        this.clock = clock;
        this.board = board;
        this.rows = rows;
    }

    /** The sweep's checkpoint write, which the MCP table reaches through this service (card://JAVA-1876). */
    public CheckpointService checkpoints() {
        return checkpoints;
    }

    /**
     * JAVA-515: the board lives in memory, so a restart of app-api emptied it while agents kept
     * working -- and a heartbeat only renews a session, never starts one, so their cards stayed dark
     * until the next "start" write. Its first use after start-up puts back every run still alive;
     * from there the heartbeat and the writes renew them like any other session.
     */
    AgentWorkBoard board() {
        if (!restored) {
            synchronized (board) {
                if (!restored) {
                    runs.live().forEach(live -> board.restore(live.run().projectId(), live.run().cardId(),
                            live.cardKey(), live.run().agent(), live.run().startedAt(), live.run().lastSeenAt()));
                    restored = true;
                }
            }
        }
        return board;
    }

    public List<AgentWorkView> active(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return board().active(projectId);
    }

    /**
     * JAVA-1586, JAVA-1668: whether the session working the card {@code workingOn} (its key) is a review: the card is
     * in Review and this account has a live session on it (see {@link ReviewCreationGuard}). A write naming no card
     * is not judged.
     */
    public boolean reviewing(UUID accountId, UUID projectId, String workingOn) {
        if (workingOn == null || workingOn.isBlank()) {
            return false;
        }
        CardView card = cards.get(accountId, projectId, workingOn.strip());
        return ReviewCreationGuard.reviewing(active(accountId, projectId), card.id(), card.status(), accountId);
    }

    /** JAVA-561: whether an agent of {@code accountId} is working the card right now. No access check:
     *  the caller asks about a card its own window was handed. */
    public boolean isWorking(UUID accountId, UUID projectId, UUID cardId) {
        return board().active(projectId).stream()
                .anyMatch(view -> view.cardId().equals(cardId) && accountId.equals(view.actor().accountId()));
    }

    /**
     * {@code cards.next} (JAVA-372), minus the cards an agent is on right now. A To do card leaves
     * its column when taken, but a Review or Refine card is worked where it stands, so without this
     * two loops would review the same card. A session that dies lapses, and its card comes back.
     *
     * <p>JAVA-1122: a card whose request a person has answered comes first, oldest request first:
     * its agent freed its slot while waiting, and the answer is what it was waiting for.
     */
    public Optional<CardView> next(UUID accountId, UUID projectId, boolean beyondSprint) {
        return next(accountId, projectId, beyondSprint, List.of());
    }

    /** card://JAVA-1786: the card a slot holds, so its session starts on that card's run whatever its phase. */
    public CardView card(UUID accountId, UUID projectId, String key) {
        return cards.get(accountId, projectId, key);
    }

    /**
     * {@link #next(UUID, UUID, boolean)} minus {@code excludedKeys}: the cards other slots of the machine hold (JAVA-1786),
     * so the run the answer names is the run of a card the asking slot can claim. A key that is no card of the project
     * leaves nothing out.
     */
    public Optional<CardView> next(UUID accountId, UUID projectId, boolean beyondSprint, List<String> excludedKeys) {
        Set<UUID> working = working(projectId, idsOf(projectId, excludedKeys));
        return answered(accountId, projectId, working)
                .or(() -> ranked(accountId, projectId, beyondSprint, working, Set.of()));
    }

    /**
     * {@link #next} as a unit of work (card://JAVA-1874): in a project that executes by epic, a card of an open epic
     * answers its epic with the sweep it is worked in, and an epic another session holds passes with all its cards.
     * {@code in} bounds the ranking to cards in those statuses, empty for all (card://JAVA-2181, {@link PhasedPick}).
     * {@code phases} bounds it to the loop's phases (card://JAVA-2178), empty for all: in epic mode a unit in another
     * phase is passed inside one read of the board, never by asking again. Outside epic mode (card://JAVA-2666)
     * {@code in} is ignored whenever {@code phases} is set: the phases rank from their own statuses
     * ({@link PhasedPick#statuses(Set, boolean)}), so a caller passes {@code in} only with no phases.
     */
    public Optional<WorkPick> pick(UUID accountId, UUID projectId, boolean beyond, List<String> excludedKeys,
            Set<Status> in, Set<Phase> phases) {
        return pick(accountId, projectId, beyond, excludedKeys, idsOf(projectId, excludedKeys), in, phases);
    }

    /**
     * {@link #pick} for a caller that already holds the ids of {@code excludedKeys} (card://JAVA-2666): {@link PhasedPick}
     * asks again after each unit it passes, and must not resolve the whole passed list again each time.
     */
    public Optional<WorkPick> pick(UUID accountId, UUID projectId, boolean beyond, List<String> excludedKeys,
            Set<UUID> excludedIds, Set<Status> in, Set<Phase> phases) {
        Set<UUID> working = working(projectId, excludedIds);
        Optional<CardView> answered = answered(accountId, projectId, working);
        if (answered.isPresent() || sweeps == null || !sweeps.epicMode(projectId)) {
            // card://JAVA-2666: no card stands for a sweep here, so a phase ranks from its own status only.
            Set<Status> own = phases.isEmpty() ? in : PhasedPick.statuses(phases, false);
            return answered.or(() -> ranked(accountId, projectId, beyond, working, own)).map(WorkPick::alone);
        }
        return sweeps.pick(projectId, working, InFlightReviews.keysIn(excludedKeys), phases, this::capabilityHeld,
                skip -> ranked(accountId, projectId, beyond, skip, in), key -> cards.get(accountId, projectId, key));
    }

    Set<UUID> awaitingAnswer(UUID projectId) {
        return requests.live(projectId).stream().filter(r -> r.status() == CardRequest.Status.OPEN)
                .map(CardRequest::cardId).collect(java.util.stream.Collectors.toSet());
    }

    /** The cards whose required capability is still missing, from one project-wide evaluation. */
    public Set<UUID> capabilityHeldIds(UUID projectId) {
        return capabilityRules == null ? Set.of() : capabilityRules.heldIds(projectId);
    }

    boolean capabilityHeld(WorkPick unit) {
        return CapabilityRules.held(capabilityRules, unit);
    }

    /** {@link #card} as the unit the slot holding it works: its epic and sweep in a project that executes by epic. */
    public WorkPick unit(UUID accountId, UUID projectId, String key) {
        return sweeps == null
                ? WorkPick.alone(card(accountId, projectId, key))
                : InFlightReviews.unit(sweeps, projectId, key, found -> cards.get(accountId, projectId, found));
    }

    /** card://JAVA-2666: the ids of the cards behind {@code keys}, from one read of the stored rows ({@link WorkingCards}). */
    Set<UUID> idsOf(UUID projectId, Collection<String> keys) {
        return WorkingCards.idsOf(rows, projectId, keys);
    }

    /** card://JAVA-2668: {@link PreferredRun} asks for the working set by key; the keys cost one read, never a view each. */
    Set<UUID> working(UUID accountId, UUID projectId, List<String> excludedKeys) {
        return working(projectId, idsOf(projectId, excludedKeys));
    }

    private Set<UUID> working(UUID projectId, Set<UUID> excludedIds) {
        return CapabilityRules.leavingOut(capabilityRules, projectId,
                WorkingCards.of(board().active(projectId), awaitingAnswer(projectId), excludedIds));
    }

    /**
     * card://JAVA-2668: whether the project executes epic by epic. {@link PreferredRun} asks through this method and
     * {@link #ties}, never a field: this bean is a CDI client proxy in production, whose own fields are null.
     */
    public boolean epicMode(UUID projectId) {
        return sweeps != null && sweeps.epicMode(projectId);
    }

    /** The first {@code limit} eligible cards of {@link CardService#nextTies}, for {@link PreferredRun}. */
    List<CardView> ties(UUID accountId, UUID projectId, Set<UUID> skip, boolean beyondSprint, Set<Status> statuses,
            int limit) {
        return cards.nextTies(accountId, projectId, skip, beyondSprint, statuses, limit);
    }

    Optional<CardView> answered(UUID accountId, UUID projectId, Set<UUID> working) {
        // A closed card or a card assigned to a person since the answer is no longer an agent's to resume.
        return requests.live(projectId).stream()
                .filter(request -> request.status() != CardRequest.Status.OPEN && !working.contains(request.cardId()))
                .map(request -> AiCardRows.resumable(rows, projectId, request.cardId()))
                .flatMap(Optional::stream).findFirst()
                .map(card -> cards.get(accountId, projectId, card.id().toString()));
    }

    Optional<CardView> ranked(UUID accountId, UUID projectId, boolean beyond, Set<UUID> skip, Set<Status> in) {
        // JAVA-1146: a sprint that is all blocked sends the agent on, only when it asks.
        return cards.next(accountId, projectId, skip, false, in)
                .or(() -> beyond ? cards.next(accountId, projectId, skip, true, in) : Optional.empty());
    }

    /**
     * JAVA-120: {@link #active} over every project the caller can see, archived ones included --
     * an agent can still be working a card there. Only projects with work come back, each session
     * joined to its card, so a surface that shows no board still has the title. A card deleted
     * while it was being worked is left out rather than failing the whole read.
     */
    public List<ProjectWorkView> activeEverywhere(UUID accountId) {
        List<ProjectWorkView> result = new ArrayList<>();
        for (ProjectView project : projects.list(accountId, null, false, null)) {
            List<WorkingCardView> items = new ArrayList<>();
            for (AgentWorkView work : board().active(project.id())) {
                try {
                    items.add(new WorkingCardView(work, cards.get(accountId, project.id(), work.cardId().toString())));
                } catch (OfficiumException deleted) {
                    // Its session expires on its own; the rest of the read still stands.
                }
            }
            if (!items.isEmpty()) {
                result.add(new ProjectWorkView(project, items));
            }
        }
        return result;
    }

    /** One project's share of {@link #activeEverywhere}. */
    public record ProjectWorkView(ProjectView project, List<WorkingCardView> items) {
    }

    public record WorkingCardView(AgentWorkView work, CardView card) {
    }

    /** @return the live session, or empty once stopped. */
    public Optional<AgentWorkView> setActivelyWorking(UUID accountId, UUID projectId, String cardKeyOrId,
            boolean activelyWorking, Actor actor) {
        CardView card = requireRunnableCard(accountId, projectId, cardKeyOrId);
        if (!activelyWorking) {
            // Stopping is always allowed, so a session left on an epic from before JAVA-292 can end.
            runs.stopped(card.id(), actor);
            if (board().stop(projectId, card.id())) {
                publish(projectId, card, actor);
            }
            return Optional.empty();
        }
        requireWorkable(projectId, card);
        runs.started(projectId, card.id(), actor);
        AgentWorkView view = board().start(projectId, card.id(), card.key(), actor);
        publish(projectId, card, actor);
        return Optional.of(view);
    }

    public AgentWorkView reportStatus(UUID accountId, UUID projectId, String cardKeyOrId, String text, Actor actor) {
        if (text == null || text.isBlank()) {
            throw OfficiumException.badRequest("status_text_required", "A status needs text");
        }
        CardView card = requireRunnableCard(accountId, projectId, cardKeyOrId);
        requireWorkable(projectId, card);
        runs.started(projectId, card.id(), actor);
        AgentWorkView view = board().report(projectId, card.id(), card.key(), actor, text);
        publish(projectId, card, actor);
        return view;
    }

    /**
     * JAVA-186: a heartbeat from the harness of {@code accountId}'s agent on {@code machine} -- every
     * session it has live there is renewed and its run seen, so a long command neither lapses the
     * session nor loses its time (JAVA-50). The board only refetches when a line was added; the model and
     * effort it names (JAVA-584) ride along with that refetch.
     *
     * @param cards JAVA-1811: only the sessions on these cards (key or id) are renewed; null renews all of them
     * @return the cards it kept alive, with their ids (JAVA-2157: the spend cap's orders are looked up by id); empty
     *         when that machine is working none.
     */
    public List<AgentWorkBoard.Beaten> beat(UUID accountId, String machine, String text, String model,
            String effort, String harness, List<String> cards) {
        List<AgentWorkBoard.Beaten> beaten = board().beat(accountId, machine, text, model, effort, harness, cards);
        Instant now = Instant.now(clock);
        for (AgentWorkBoard.Beaten hit : beaten) {
            runs.seen(hit.cardId(), hit.actor());
            if (text != null && !text.isBlank()) {
                activity.publish("card.working", hit.projectId(), hit.cardId(), hit.cardKey(), null, hit.actor(), now);
            }
        }
        return beaten;
    }

    /**
     * JAVA-200: the cards a session left in progress and nobody is working now -- its latest run has
     * no live session on the board. That is what a session that died mid-task leaves behind, and what
     * the autoloop resumes before it picks a new card. card://JAVA-2764: the lock is the account, not
     * the machine: any machine of the account that ran it gets it back, {@code machine}'s own first.
     * Two machines never build it at once: next-run and claim pass a unit another machine leases.
     * Another account never sees it; a person frees it by moving it back to To do.
     */
    public List<ResumableView> resumable(UUID accountId, UUID projectId, String machine) {
        if (machine == null || machine.isBlank()) {
            throw OfficiumException.badRequest("machine_required", "Say which machine to look for");
        }
        guard.requireAccess(projectId, accountId);
        Set<UUID> live = new HashSet<>(board().active(projectId).stream().map(AgentWorkView::cardId).toList());
        Set<UUID> working = CapabilityRules.leavingOut(capabilityRules, projectId, live);
        // JAVA-1122: a card whose request still waits on a person is waiting, not unfinished work.
        working.addAll(awaitingAnswer(projectId));
        // card://JAVA-1470: in card mode an epic is never a unit; its status follows its children.
        boolean epicMode = sweeps != null && sweeps.epicMode(projectId);
        List<ResumableView> left = ResumableCards.of(rows, projectId, working, epicMode, runs, accountId,
                machine.strip(),
                id -> cards.get(accountId, projectId, id.toString()));
        return !epicMode ? left : sweeps.asUnits(projectId, left, live, key -> cards.get(accountId, projectId, key));
    }

    public record ResumableView(CardView card, RunView lastRun) {
    }

    /** Wire shape of a card's agent run (contract §8.4). */
    public record RunView(ActorJson agent, String machine, Instant startedAt, Instant lastSeenAt, Instant endedAt) {

        static RunView of(AgentRun run) {
            return new RunView(ActorJson.of(run.agent()), run.agent().machine(), run.startedAt(), run.lastSeenAt(),
                    run.endedAt());
        }
    }

    /** What an agent's write to a card says about its work on it. */
    public enum Signal {
        STARTS, STOPS, CONTINUES;

        /** In progress is working on it; any other column is having put it down. */
        public static Signal ofMove(Status status) {
            return status == Status.DOING ? STARTS : STOPS;
        }

        public static Signal ofRunState(RunState runState) {
            return runState == RunState.RUNNING ? STARTS : STOPS;
        }
    }

    /**
     * JAVA-44 (user report, 2026-09-24: no card had ever lit up on the board). The indicator hung on
     * every agent remembering {@code cards.setActivelyWorking}, and on it reporting at least every
     * ten minutes; in practice neither happened. Now the agent's own writes say it: moving a card to
     * In progress or setting it running starts the session, moving it anywhere else or ending the
     * run stops it, and any other write to a card it is working renews it -- a write never STARTS a
     * session by itself, or an agent tidying twenty cards would light up twenty. Only the MCP
     * operations call this: a person's write says nothing about an agent. A human card is skipped,
     * since no agent runs one.
     */
    public void follow(UUID projectId, UUID cardId, String cardKey, String executor, Actor actor, Signal signal) {
        if (Executor.fromWire(executor) == Executor.HUMAN) {
            return;
        }
        // The run (JAVA-50) follows the same signals as the session: what lights the card up is what
        // is timed, so the board and the timesheet can't disagree about when an agent was working.
        boolean changed = switch (signal) {
            case STARTS -> {
                runs.started(projectId, cardId, actor);
                board().start(projectId, cardId, cardKey, actor);
                yield true;
            }
            case STOPS -> {
                runs.stopped(cardId, actor);
                yield board().stop(projectId, cardId);
            }
            case CONTINUES -> {
                runs.seen(cardId, actor);
                yield board().renew(projectId, cardId, actor);
            }
        };
        if (changed) {
            activity.publish("card.working", projectId, cardId, cardKey, null, actor, Instant.now(clock));
        }
    }

    public void follow(UUID projectId, CardView card, Actor actor, Signal signal) {
        // An epic is worked through its children (JAVA-292): moving one to In progress, which its
        // rules allow once it has children, says nothing about an agent working it.
        if (signal != Signal.STARTS || !Category.EPIC.wire().equals(card.category())) {
            follow(projectId, card.id(), card.key(), card.executor(), actor, signal);
        }
    }

    /** {@link Signal#CONTINUES} for a write that answers with the card's id only (a comment, a time
     *  entry): renewing needs no executor, because only an AI card ever has a session to renew. */
    public void continues(UUID projectId, UUID cardId, Actor actor) {
        runs.seen(cardId, actor);
        if (board().renew(projectId, cardId, actor)) {
            activity.publish("card.working", projectId, cardId, null, null, actor, Instant.now(clock));
        }
    }

    private CardView requireRunnableCard(UUID accountId, UUID projectId, String cardKeyOrId) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        CardView card = cards.get(accountId, projectId, cardKeyOrId);
        // A human card is never run by an agent (JDB-239), so nobody can be actively working it.
        CardRules.requireRunnable(Executor.fromWire(card.executor()), RunState.RUNNING);
        return card;
    }

    /** An epic is worked directly only as a unit, in a project that executes by epic (card://JAVA-1874). */
    private void requireWorkable(UUID projectId, CardView card) {
        AiCardRows.requireWorkable(sweeps, projectId, card);
    }

    private void publish(UUID projectId, CardView card, Actor actor) {
        activity.publish("card.working", projectId, card.id(), card.key(), null, actor, Instant.now(clock));
    }
}
