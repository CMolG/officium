package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The autoloops working a project (card://JAVA-1528): each supervisor beats every poll with its machine's
 * heartbeat token, saying whether its slots work cards ({@code running}) or it waits in standby for an order
 * ({@code idle}); the board shows the caller's loops as OFFLINE, IDLE or RUNNING and queues a {@code start} or a
 * {@code stop}, which the loop's next beat takes. Kept in memory, like the agent windows: a restart forgets the
 * loops until they beat again, a few seconds later, and an order queued just before it is lost (the button asks
 * again). Orders reach only the caller's own loops.
 */
@ApplicationScoped
public class AutoloopService {

    private static final Logger LOG = Logger.getLogger(AutoloopService.class);

    /** No beat for this long and a loop is offline: three missed beats at the supervisor's 20 s. */
    static final Duration OFFLINE_AFTER = Duration.ofSeconds(90);
    static final int MAX_LOOPS = 20;
    /** A loop silent this long is forgotten, so machine names that changed never fill the cap. */
    static final Duration FORGET_AFTER = Duration.ofHours(1);
    private static final int MAX_TARGET = 200;
    private static final int MAX_SLOTS = 64;
    private static final Pattern CARD = Pattern.compile("[A-Z][A-Z0-9]{0,15}-[0-9]{1,9}");
    private static final Pattern MACHINE = Pattern.compile("[A-Za-z0-9._-]{1,128}");

    /** What the board shows: the most active of the caller's loops on the project. */
    public enum State {
        OFFLINE, IDLE, RUNNING;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private record Key(UUID accountId, UUID projectId, String machine) {
    }

    /**
     * A heavy test run holding the machine (card://JAVA-2292): the other slots are paused for it. {@code slot} is the
     * holder's, null for a person's run; {@code card} its card key, null when none; {@code since} epoch millis.
     */
    public record Pause(Integer slot, String card, Long since) {
    }

    private record Loop(State state, Instant lastBeatAt, Integer slots, String target, String pending, Pause pause) {
    }

    /** One loop as the board sees it; {@code pending} is the order its next beat takes, null when none. */
    public record LoopView(String machine, String state, Instant lastBeatAt, Integer slots, String target,
            String pending, Pause pause, AutoloopFaults.FaultView fault) {
    }

    /** {@code gate}: the project's integration gate (JAVA-1820), null when it saved no rules. */
    public record StatusView(UUID projectId, String state, String pending, List<LoopView> loops,
            IntegrationGateService.GateView gate) {
    }

    /**
     * What a beat answers: the order to apply now, null when none. {@code reason} and {@code gate} are set only when
     * the integration gate stopped the loop (JAVA-1820). {@code sweep} is a Systema sweep the loop owns the branch of
     * and is to run (JAVA-1615), null when none.
     */
    public record Order(String command, String reason, IntegrationGateService.GateView gate,
            SweepOrders.Sweep sweep) {

        public Order(String command) {
            this(command, null, null, null);
        }

        public Order(String command, String reason, IntegrationGateService.GateView gate) {
            this(command, reason, gate, null);
        }
    }

    private final Map<Key, Loop> loops = new ConcurrentHashMap<>();
    private final AutoloopFaults faults = new AutoloopFaults();
    private final ProjectAccessGuard guard;
    private final ActivityPublisher activity;
    private final IntegrationGateService gates;
    private final Clock clock;
    /** The Systema sweeps handed to a loop's beat (JAVA-1615); null in a bare unit test. */
    @Inject
    SweepOrders sweeps;

    @Inject
    public AutoloopService(ProjectAccessGuard guard, ActivityPublisher activity, IntegrationGateService gates) {
        this(guard, activity, gates, Clock.systemUTC());
    }

    AutoloopService(ProjectAccessGuard guard, ActivityPublisher activity, Clock clock) {
        this(guard, activity, null, clock);
    }

    AutoloopService(ProjectAccessGuard guard, ActivityPublisher activity, IntegrationGateService gates,
            Clock clock) {
        this.guard = guard;
        this.activity = activity;
        this.gates = gates;
        this.clock = clock;
    }

    /** The integration gate (JAVA-1820), whose rules the MCP and REST surfaces set. */
    public IntegrationGateService gate() {
        return gates;
    }

    /** A supervisor's beat: its state, how many slots and which control branch; answers the order waiting for it. */
    public Order heartbeat(UUID accountId, UUID projectId, String machine, String state, Integer slots,
            String target, Actor actor) {
        return heartbeat(accountId, projectId, machine, state, slots, target, null, actor);
    }

    /** The same beat, saying the loop is paused for a heavy run (card://JAVA-2292); null when it is not. */
    public Order heartbeat(UUID accountId, UUID projectId, String machine, String state, Integer slots,
            String target, Pause pause, Actor actor) {
        return heartbeat(accountId, projectId, machine, state, slots, target, pause, null, null, actor);
    }

    /**
     * The same beat, saying what the loop accepts ({@code systema.sweep}) and how its last sweep order went
     * (card://JAVA-1615); the answer carries the sweep to run, when this loop owns the branch of a queued request.
     */
    public Order heartbeat(UUID accountId, UUID projectId, String machine, String state, Integer slots,
            String target, Pause pause, List<String> accepts, SweepOrders.Report sweepReport, Actor actor) {
        ProjectAccessGuard.Access access = guard.requireAccess(projectId, accountId);
        Beat beat = record(accountId, projectId, machine, state, slots, target, checked(pause), actor);
        // The gate runs after the lock is released (it reads the database and may write a card). Only an editor's
        // beat may write a wall; a viewer's still gets the gate in its order.
        IntegrationGateService.GateView gate = gateOnBeat(projectId, beat.branch(),
                access.role().atLeast(Role.EDITOR));
        // A sweep waits behind an open (blocking) gate: the loop is being stopped or held, so it is handed no work.
        // The request stays QUEUED and goes out on the first beat after the gate closes (or expires, JAVA-1615).
        if (gate == null || !gate.open()) {
            return new Order(beat.order(), null, null,
                    sweepFor(projectId, machine, beat.branch(), accepts, sweepReport));
        }
        // An open gate: a running loop stops, and a waiting one is not started (JAVA-1820).
        return beat.reported() == State.RUNNING
                ? new Order("stop", "integration gate: " + gate.firstMessage(), gate)
                : new Order(null, null, gate);
    }

    private SweepOrders.Sweep sweepFor(UUID projectId, String machine, String branch, List<String> accepts,
            SweepOrders.Report report) {
        return sweeps == null ? null : sweeps.forLoop(projectId, machine, branch, accepts, report, Instant.now(clock));
    }

    private record Beat(String order, String branch, State reported) {
    }

    /** The beat's effect on the loops, under the lock: the order it takes and the branch it names. */
    private synchronized Beat record(UUID accountId, UUID projectId, String machine, String state, Integer slots,
            String target, Pause pause, Actor actor) {
        Key key = new Key(accountId, projectId, requireMachine(machine));
        State reported = parse(state);
        Instant now = Instant.now(clock);
        if (slots != null && (slots < 0 || slots > MAX_SLOTS)) {
            throw OfficiumException.badRequest("invalid_autoloop_slots", "A loop has 0 to " + MAX_SLOTS + " slots");
        }
        if (target != null && target.strip().length() > MAX_TARGET) {
            throw OfficiumException.badRequest("invalid_autoloop_target",
                    "A control branch is at most " + MAX_TARGET + " characters");
        }
        loops.entrySet().removeIf(e -> e.getValue().lastBeatAt().plus(FORGET_AFTER).isBefore(now));
        Loop before = loops.get(key);
        if (before == null && countOf(accountId) >= MAX_LOOPS) {
            throw OfficiumException.conflict("too_many_autoloops",
                    "An account keeps at most " + MAX_LOOPS + " autoloops beating");
        }
        String pending = before == null ? null : before.pending();
        String order = deliverable(pending, reported) ? pending : null;
        String branch = target == null || target.isBlank() ? null : target.strip();
        loops.put(key, new Loop(reported, now, slots, branch, null, pause));
        if (before == null || live(before, now) != reported || pending != null
                || !java.util.Objects.equals(before.pause(), pause)) {
            activity.publish("autoloop.changed", projectId, null, null, null, actor, now);
        }
        return new Beat(order, branch, reported);
    }

    /** The machine watcher's report, with the heartbeat token (card://JAVA-2233); see {@link AutoloopFaults}. */
    public synchronized void reportFault(UUID accountId, UUID projectId, String machine, String kind, String phase,
            String rung, Long since, Actor actor) {
        guard.requireAccess(projectId, accountId);
        Instant now = Instant.now(clock);
        faults.report(accountId, projectId, requireMachine(machine), kind, phase, rung, since, now);
        activity.publish("autoloop.changed", projectId, null, null, null, actor, now);
    }

    public synchronized StatusView status(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return view(accountId, projectId, Instant.now(clock));
    }

    /**
     * Queues {@code start} for the caller's loops waiting in standby; refused when none waits, and while the
     * integration gate is open (JAVA-1820): the merge it asks for comes first.
     */
    public synchronized StatusView start(UUID accountId, UUID projectId, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        IntegrationGateService.GateView gate = gateOf(projectId, branchOf(accountId, projectId, Instant.now(clock)));
        if (gate != null && gate.open()) {
            throw OfficiumException.conflict("integration_gate_open", "The integration gate is open"
                    + (gate.branch() == null ? "" : " on " + gate.branch()) + ": " + gate.firstMessage()
                    + (gate.wallCard() == null ? "" : " Merge it first (" + gate.wallCard() + ")."));
        }
        return order(accountId, projectId, actor, "start", State.IDLE, "no_idle_autoloop",
                "No autoloop of yours is waiting on this project: start one in standby (/autoloop standby)");
    }

    /** Queues {@code stop} for the caller's running loops; each stops its sessions and waits in standby. */
    public synchronized StatusView stop(UUID accountId, UUID projectId, Actor actor) {
        return order(accountId, projectId, actor, "stop", State.RUNNING, "no_running_autoloop",
                "No autoloop of yours is running on this project");
    }

    private StatusView order(UUID accountId, UUID projectId, Actor actor, String command, State from, String code,
            String message) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        Instant now = Instant.now(clock);
        List<Map.Entry<Key, Loop>> targets = loops.entrySet().stream()
                .filter(e -> e.getKey().accountId().equals(accountId) && e.getKey().projectId().equals(projectId))
                .filter(e -> live(e.getValue(), now) == from).toList();
        if (targets.isEmpty()) {
            throw OfficiumException.conflict(code, message);
        }
        targets.forEach(e -> loops.put(e.getKey(), new Loop(e.getValue().state(), e.getValue().lastBeatAt(),
                e.getValue().slots(), e.getValue().target(), command, e.getValue().pause())));
        activity.publish("autoloop.changed", projectId, null, null, null, actor, now);
        return view(accountId, projectId, now);
    }

    private StatusView view(UUID accountId, UUID projectId, Instant now) {
        List<Map.Entry<Key, Loop>> mine = loops.entrySet().stream()
                .filter(e -> e.getKey().accountId().equals(accountId) && e.getKey().projectId().equals(projectId))
                .sorted(Comparator.comparing(e -> e.getKey().machine())).toList();
        State state = mine.stream().map(e -> live(e.getValue(), now)).max(Comparator.naturalOrder())
                .orElse(State.OFFLINE);
        String pending = mine.stream().map(e -> e.getValue().pending()).filter(p -> p != null).findFirst()
                .orElse(null);
        List<LoopView> views = new ArrayList<>(mine.stream()
                .map(e -> new LoopView(e.getKey().machine(), live(e.getValue(), now).wire(),
                        e.getValue().lastBeatAt(), e.getValue().slots(), e.getValue().target(),
                        e.getValue().pending(), live(e.getValue(), now) == State.OFFLINE ? null : e.getValue().pause(),
                        faults.of(accountId, projectId, e.getKey().machine(), now)))
                .toList());
        // A machine that cannot beat (its WSL hung) is still on the board, offline, with its fault.
        faults.machines(accountId, projectId, now).stream()
                .filter(machine -> views.stream().noneMatch(v -> v.machine().equals(machine)))
                .forEach(machine -> views.add(new LoopView(machine, State.OFFLINE.wire(), null, null, null, null, null,
                        faults.of(accountId, projectId, machine, now))));
        return new StatusView(projectId, state.wire(), pending, views,
                gateOf(projectId, branchOf(accountId, projectId, now)));
    }

    /**
     * Whether any loop of the account is running on the project now (JAVA-1534). Project level on purpose: the
     * liaison sends a slot's machine and the beat carries the loop's, so no name is matched.
     */
    public synchronized boolean running(UUID accountId, UUID projectId) {
        Instant now = Instant.now(clock);
        return loops.entrySet().stream()
                .anyMatch(e -> e.getKey().accountId().equals(accountId) && e.getKey().projectId().equals(projectId)
                        && live(e.getValue(), now) == State.RUNNING);
    }

    /** The control branch of the caller's most recent live loop that names one. */
    private String branchOf(UUID accountId, UUID projectId, Instant now) {
        return loops.entrySet().stream()
                .filter(e -> e.getKey().accountId().equals(accountId) && e.getKey().projectId().equals(projectId))
                .filter(e -> live(e.getValue(), now) != State.OFFLINE && e.getValue().target() != null)
                .max(Comparator.comparing(e -> e.getValue().lastBeatAt())).map(e -> e.getValue().target())
                .orElse(null);
    }

    private IntegrationGateService.GateView gateOf(UUID projectId, String branch) {
        return gates == null ? null : gates.view(projectId, branch);
    }

    /** The gate on a beat, wall included; a gate that fails to answer never fails the beat. */
    private IntegrationGateService.GateView gateOnBeat(UUID projectId, String branch, boolean mayWrite) {
        try {
            return gates == null ? null : gates.onBeat(projectId, branch, mayWrite);
        } catch (RuntimeException ex) {
            LOG.warnf("The integration gate of %s did not answer a beat: %s", projectId, ex.getMessage());
            return null;
        }
    }

    /** A loop's state now: offline once its beats stopped, whatever it said last. */
    private static State live(Loop loop, Instant now) {
        return loop.lastBeatAt().plus(OFFLINE_AFTER).isBefore(now) ? State.OFFLINE : loop.state();
    }

    /** An order a loop takes: start while it waits, stop while it runs; one it already obeys is spent. */
    private static boolean deliverable(String pending, State reported) {
        return "start".equals(pending) && reported == State.IDLE || "stop".equals(pending) && reported == State.RUNNING;
    }

    private long countOf(UUID accountId) {
        return loops.keySet().stream().filter(key -> key.accountId().equals(accountId)).count();
    }

    /** A pause names a slot 1..64 and a card key, or neither; anything else is a bad beat. */
    private static Pause checked(Pause pause) {
        if (pause == null) {
            return null;
        }
        if (pause.slot() != null && (pause.slot() < 1 || pause.slot() > MAX_SLOTS)
                || pause.card() != null && !CARD.matcher(pause.card()).matches()) {
            throw OfficiumException.badRequest("invalid_autoloop_pause",
                    "A pause names a slot from 1 to " + MAX_SLOTS + " and a card key like JAVA-123");
        }
        return pause;
    }

    private static String requireMachine(String machine) {
        String value = machine == null ? "" : machine.strip();
        if (!MACHINE.matcher(value).matches()) {
            throw OfficiumException.badRequest("machine_required",
                    "Say which machine beats: letters, digits, dots, dashes or underscores");
        }
        return value;
    }

    private static State parse(String state) {
        if ("running".equals(state)) {
            return State.RUNNING;
        }
        if ("idle".equals(state)) {
            return State.IDLE;
        }
        throw OfficiumException.badRequest("invalid_autoloop_state", "An autoloop beats `running` or `idle`");
    }
}
