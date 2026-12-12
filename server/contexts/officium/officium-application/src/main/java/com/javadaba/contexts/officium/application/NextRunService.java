package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.EpicUnit;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.Provider;
import com.javadaba.contexts.officium.domain.RunMatrix;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ToolTier;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * What a loop slot's supervisor asks before it launches a session (card://JAVA-1587, JAVA-1786, JAVA-1890) and before
 * a session may end (card://JAVA-2004): the run the next session starts on, and whether the unit a session holds still
 * has work for it. {@code GET .../autoloop/next-run} and {@code GET .../autoloop/unit} answer through here, and so does
 * the flow simulation, so the lab runs the code production runs.
 *
 * <p>card://JAVA-2004: a slot asks for its next run only when it has no session, so whatever its machine still shows
 * live on the board is stale: a session that ended without putting its card down, kept lit by the next session's
 * heartbeats, which renew every session of the machine. On 2026-11-03 the pick passed JAVA-1598 as another session's
 * while {@code cards.resumable} handed it back to the same slot, which started on the pick's run and relaunched ($2.90
 * of Opus spent on reading the board). Those sessions end here first, and the slot's own unfinished unit comes before
 * the pick, as its worker resumes before it picks.
 */
@ApplicationScoped
public class NextRunService {

    private static final int MAX_LEASE_ATTEMPTS = 8;

    private final AgentWorkService agentWork;
    private final RoleMatrixService roleMatrices;
    private final ServerWorkflowAuthor author;
    private final UnitLeaseService leases;
    private final RoutingService routing;

    public NextRunService(AgentWorkService agentWork, RoleMatrixService roleMatrices,
            ServerWorkflowAuthor author, UnitLeaseService leases) {
        this(agentWork, roleMatrices, author, leases, null);
    }

    /** {@code routing}: the project's active routing lockfile, when it has one, chooses the model (card://JAVA-2609). */
    @Inject
    public NextRunService(AgentWorkService agentWork, RoleMatrixService roleMatrices,
            ServerWorkflowAuthor author, UnitLeaseService leases, RoutingService routing) {
        this.agentWork = agentWork;
        this.roleMatrices = roleMatrices;
        this.author = author;
        this.leases = leases;
        this.routing = routing;
    }

    /**
     * {@code card}: the claim the slot holds, whose unit's run comes back whatever else is true. {@code machine}: the
     * slot's own; without it, the pick alone answers, as before JAVA-2004. {@code exclude}: the units other slots hold.
     * {@code phases}: the loop's {@code --phases}, which bound the pick and the slot's own unfinished unit alike, by
     * the phase its sweep is in (card://JAVA-2178); a held {@code card} is answered whatever the phase.
     */
    public NextRun next(UUID accountId, UUID projectId, String machine, String card, List<String> exclude,
            Set<Phase> phases) {
        return next(accountId, projectId, machine, card, exclude, phases, Set.of());
    }

    /**
     * {@code envDown} (card://JAVA-2851): the environments the supervisor's preflight found down, suite names and
     * {@code dev-api}. The pick leaves out a review unit that needs one ({@link EnvironmentNeeds}); other phases, a
     * held {@code card} and the slot's own unfinished unit are answered whatever is down.
     */
    public NextRun next(UUID accountId, UUID projectId, String machine, String card, List<String> exclude,
            Set<Phase> phases, Set<String> envDown) {
        boolean mine = machine != null && !machine.isBlank();
        if (mine) {
            endStale(accountId, projectId, machine.strip());
        }
        Set<UUID> awaiting = agentWork.awaitingAnswer(projectId);
        Predicate<WorkPick> waiting = unit -> awaiting.contains(unit.card().id())
                || (unit.sweep() == null && unit.card().blocked());
        List<String> passed = new ArrayList<>(exclude);
        if (card != null && !card.isBlank()) {
            WorkPick held = agentWork.unit(accountId, projectId, card.strip());
            // card://JAVA-2601: the held unit is answered only to the machine that leases it. Another machine's live
            // lease means two slots would build the same unit, so this one falls through to the leased pick instead.
            if (!waiting.test(held) && !agentWork.capabilityHeld(held)
                    && (!mine || leases.acquire(projectId, held.card().key(), machine))) {
                return runOf(projectId, held);
            }
            passed.add(held.card().key());
        }
        if (mine) {
            passed.addAll(leases.heldByOthers(projectId, machine));
        }
        // A standalone Doing card can resume only in Action. An epic can aggregate it into another phase.
        if (mine && (phases.isEmpty() || phases.contains(Phase.ACTION) || agentWork.epicMode(projectId))) {
            Optional<WorkPick> unfinished = agentWork.resumable(accountId, projectId, machine.strip()).stream()
                    .map(left -> agentWork.unit(accountId, projectId, left.card().key()))
                    .filter(unit -> unit.workable() && !waiting.test(unit) && !agentWork.capabilityHeld(unit)
                            && !passed.contains(unit.card().key())
                            && (phases.isEmpty() || phases.contains(PhasedPick.phaseOf(unit))))
                    .findFirst();
            if (unfinished.isPresent() && leases.acquire(projectId, unfinished.get().card().key(), machine)) {
                return runOf(projectId, unfinished.get());
            }
        }
        return leased(accountId, projectId, mine ? machine : null, passed, phases,
                EnvironmentNeeds.leavingOut(envDown).or(waiting));
    }

    /**
     * The pick, leased to the asking machine (card://JAVA-2188): a unit another machine took between the read and the
     * lease is passed and the pick asked again, a bounded number of times, so it ends. It looks beyond the sprint as the
     * session's own fallback does (card://JAVA-2313): answering none sent the slot to another run.
     */
    private NextRun leased(UUID accountId, UUID projectId, String machine, List<String> passed, Set<Phase> phases,
            Predicate<WorkPick> leaveOut) {
        List<String> skipped = new ArrayList<>(passed);
        for (int attempt = 0; attempt < MAX_LEASE_ATTEMPTS; attempt++) {
            Optional<WorkPick> pick = PhasedPick.pick(agentWork, accountId, projectId, true, skipped, phases, leaveOut);
            if (pick.isEmpty()) {
                return NextRun.NONE;
            }
            String key = pick.get().card().key();
            if (machine == null || leases.acquire(projectId, key, machine)) {
                return runOf(projectId, pick.get());
            }
            skipped.add(key);
        }
        return NextRun.NONE;
    }

    /**
     * A machine's claim on the unit of {@code card} (card://JAVA-2188): {@code held} is false, with the machine that
     * holds it, when another machine's lease is live. The access check is the unit's own read.
     */
    public Claim claim(UUID accountId, UUID projectId, String machine, String card) {
        String key = agentWork.unit(accountId, projectId, card.strip()).card().key();
        boolean held = leases.acquire(projectId, key, machine);
        return new Claim(key, held, held
                ? UnitLeaseService.normal(machine)
                : leases.holder(projectId, key).map(lease -> lease.machine()).orElse(null));
    }

    /** Puts the unit down: only the machine that holds the lease can. */
    public void unclaim(UUID accountId, UUID projectId, String machine, String card) {
        leases.release(projectId, agentWork.unit(accountId, projectId, card.strip()).card().key(), machine);
    }

    /** Ends every session {@code machine} still shows live on the project's board; returns their keys. */
    public List<String> endStale(UUID accountId, UUID projectId, String machine) {
        List<String> ended = new ArrayList<>();
        for (AgentWorkView live : agentWork.active(accountId, projectId)) {
            ActorJson actor = live.actor();
            if (accountId.equals(actor.accountId()) && machine.equalsIgnoreCase(actor.machine())) {
                agentWork.setActivelyWorking(accountId, projectId, live.cardId().toString(), false,
                        Actor.agent(accountId, actor.agentName(), actor.machine()));
                ended.add(live.cardKey());
            }
        }
        return ended;
    }

    /**
     * The done gate (card://JAVA-2004): whether the unit {@code card} is in still has work a session can do now, which
     * the pick would hand straight back to the next session: an action sweep that names a checkpoint to build, or a
     * card still In progress that nothing holds back. On 2026-11-03 two sessions in a row committed a slice of
     * JAVA-1601 and ended with {@code done}; each next one paid a start and a context read to go on. A review ends
     * with its verdicts and moves its cards on its own, so nothing here holds it.
     */
    public UnitState unitState(UUID accountId, UUID projectId, String card) {
        WorkPick unit = agentWork.unit(accountId, projectId, card.strip());
        CardView head = unit.card();
        if (agentWork.capabilityHeld(unit)) {
            return new UnitState(head.key(), head.phase(), false, null, "waiting for a required capability execution");
        }
        if (EpicUnit.epicKeyOf(head.key()).isPresent()) {
            // card://JAVA-2314: an in-flight review ends with its verdicts, which move its own cards on.
            return new UnitState(head.key(), "review", false, null, "a review ends with its verdicts");
        }
        if (unit.sweep() != null) {
            String phase = unit.sweep().phase();
            // A sweep that reaches Review is another session's to review (never the one that built it), so the
            // session that built it ends there.
            String next = unit.sweep().next();
            return next == null
                    ? new UnitState(head.key(), phase, false, null, "its sweep names no checkpoint to build now")
                    : new UnitState(head.key(), phase, true, next, next + " is the checkpoint the sweep builds now");
        }
        // An epic with no sweep has nothing for a session now: In progress is its column, not unfinished work.
        boolean open = !Category.EPIC.wire().equals(head.category()) && Status.DOING.wire().equals(head.status())
                && !head.blocked() && !agentWork.awaitingAnswer(projectId).contains(head.id());
        return new UnitState(head.key(), head.phase(), open, null, open
                ? head.key() + " is still In progress and nothing holds it back"
                : head.key() + " has left the phase a session works it in, or waits on someone");
    }

    /**
     * An epic handed out as one unit starts on its sweep's run, the same for every checkpoint (card://JAVA-1874). A
     * Refine card with no workflow is first a workflow session, on the matrix's workflow cell (JAVA-1591), not on its
     * role's run (card://JAVA-1808: answering the role's run cost a relaunch on every such card).
     */
    NextRun runOf(UUID projectId, WorkPick pick) {
        CardView card = pick.card();
        if (pick.sweep() != null) {
            // card://JAVA-2634: the sweep's view already serves its run routed and escalated (card://JAVA-2614), the
            // run its session reads; answering another one cost a relaunch on every routed or escalated unit.
            Map<String, String> sweep = pick.sweep().runConfig() == null ? Map.of() : pick.sweep().runConfig();
            NextRun run = new NextRun(card.key(), sweep.get("model"), sweep.get("effort"),
                    NextRun.widest(pick.sweep().eligibleRoles(), pick.sweep().runConfigs()), sweep.get("provider"),
                    NextRun.roleOf(pick.sweep().eligibleRoles(), pick.sweep().runConfigs(), sweep), null);
            return routed(projectId, run, pick.sweep().mods());
        }
        NextRun run = NextRun.of(card);
        if (card.workflow() != null || !Phase.REFINE.wire().equals(card.phase())) {
            return routed(projectId, run, card.mods());
        }
        if (author.ensure(projectId, card.key())) {
            return routed(projectId, run, card.mods());
        }
        return roleMatrices.effective(projectId).runs().resolve(RunMatrix.WORKFLOW, Phase.REFINE, null)
                .map(cell -> new NextRun(run.key(), cell.model(),
                        cell.effort() == null ? null : cell.effort().wire(), run.toolTier(), cell.provider(),
                        run.role(), null))
                .orElse(run);
    }

    /**
     * card://JAVA-2609: under the project's active routing lockfile the run takes its cell's primary (the role's mods
     * name the cell) and carries the trace fields; without one, or for an unrouted cell, the matrix's run stands.
     */
    private NextRun routed(UUID projectId, NextRun run, Map<String, List<String>> mods) {
        if (routing == null || run.model() == null || run.role() == null) {
            return run;
        }
        List<String> roleMods = mods == null ? List.of() : mods.getOrDefault(run.role(), List.of());
        return roleMatrices.routing(projectId).route(run.role(), roleMods, run.model())
                .map(r -> new NextRun(run.key(), r.model(), run.effort(), run.toolTier(),
                        r.provider() == null ? run.provider() : r.provider(), run.role(),
                        new Routing(r.profileVersion(), r.matrixHash(), r.cell(), r.model(), r.fallbacks())))
                .orElse(run);
    }

    /** The trace fields of a routed run (card://JAVA-2609): what the lockfile asked for, and its fallbacks. */
    public record Routing(String profileVersion, String matrixHash, String cell, String targetModel,
            List<String> fallbacks) {
    }

    /** {@code holder}: the machine that holds {@code key} after the call, whoever it is. */
    public record Claim(String key, boolean held, String holder) {
    }

    /**
     * The next card's key and the run its cell asks for; all null when nothing is eligible. {@code role}
     * (card://JAVA-2601): the eligible role whose run this is, so the slot starts as that role instead of choosing one
     * after reading the card.
     */
    public record NextRun(String key, String model, String effort, String toolTier, String provider, String role,
            Routing routing) {

        static final NextRun NONE = new NextRun(null, null, null, null, null, null, null);

        /** The run's provider reads {@code claude-code} when a cell names none (card://JAVA-2227); none when no run. */
        public NextRun {
            provider = provider == null && model != null ? Provider.CLAUDE_CODE : provider;
        }

        public static NextRun of(CardView card) {
            // card://JAVA-2634: the card's view serves its run escalated after its send-backs (card://JAVA-2614).
            Map<String, String> run = card.runConfig() == null ? Map.of() : card.runConfig();
            return new NextRun(card.key(), run.get("model"), run.get("effort"),
                    widest(card.eligibleRoles(), card.runConfigs()), run.get("provider"),
                    roleOf(card.eligibleRoles(), card.runConfigs(), run), null);
        }

        /**
         * The role a run is for: the only eligible role, else the first eligible role whose own run is the answered
         * one (model, effort and provider alike), else the first eligible role. Null when the card offers none.
         */
        static String roleOf(List<String> eligibleRoles, Map<String, ? extends Map<String, ?>> runConfigs,
                Map<String, String> run) {
            if (eligibleRoles == null || eligibleRoles.isEmpty()) {
                return null;
            }
            return eligibleRoles.stream()
                    .filter(role -> sameRun(cellOf(runConfigs, role), run))
                    .findFirst().orElse(eligibleRoles.getFirst());
        }

        private static Map<String, ?> cellOf(Map<String, ? extends Map<String, ?>> runConfigs, String role) {
            Map<String, ?> cell = runConfigs.get(role);
            return cell == null ? Map.of() : cell;
        }

        private static boolean sameRun(Map<String, ?> a, Map<String, ?> b) {
            return Objects.equals(a.get("model"), b.get("model")) && Objects.equals(a.get("effort"), b.get("effort"))
                    && Objects.equals(Objects.requireNonNullElse(a.get("provider"), Provider.CLAUDE_CODE),
                            Objects.requireNonNullElse(b.get("provider"), Provider.CLAUDE_CODE));
        }

        /**
         * The widest tier among the eligible roles that declare one (JAVA-1445): the session the run starts is held to
         * the tools all of them may use. Null when none of them declares a tier.
         */
        static String widest(List<String> eligibleRoles, Map<String, ? extends Map<String, ?>> runConfigs) {
            return eligibleRoles.stream().map(role -> runConfigs.get(role))
                    .filter(Objects::nonNull).map(cell -> cell.get("toolTier"))
                    .filter(Objects::nonNull).map(Object::toString).map(ToolTier::fromWire)
                    .max(Comparator.naturalOrder())
                    .map(ToolTier::wire).orElse(null);
        }
    }

    /**
     * {@code open}: whether the pick would hand {@code key}'s unit straight back. {@code next}: the checkpoint its sweep
     * builds now, when it names one. {@code reason}: the line a refused {@code done} prints.
     */
    public record UnitState(String key, String phase, boolean open, String next, String reason) {
    }
}
