package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.SystemaSweepRequest;
import com.javadaba.contexts.officium.domain.SystemaSweepRequest.RunnerKind;
import com.javadaba.contexts.officium.domain.SystemaSweepRequest.State;
import com.javadaba.contexts.officium.domain.ports.SystemaSweepRequests;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * How a queued Systema sweep reaches the runner that takes it (card://JAVA-1615): the autoloop that owns the branch
 * through its heartbeat, else an agent window through its waiter. The two big services only call in here.
 */
@ApplicationScoped
public class SweepOrders {

    public static final String LOOP_CAPABILITY = "systema.sweep";
    public static final String WINDOW_CAPABILITY = "systema-sweep";

    /** What a runner is told to run: the request and the branch, read from the database, never from the click. */
    public record Sweep(UUID requestId, String branch) {
    }

    /** What a loop says about the sweep it was handed: {@code running} once started, {@code failed} with a reason. */
    public record Report(UUID requestId, String state, String reason) {
    }

    private final SystemaSweepRequests requests;
    private final SweepRunners runners;

    @Inject
    public SweepOrders(SystemaSweepRequests requests, SweepRunners runners) {
        this.requests = requests;
        this.runners = runners;
    }

    /** A loop's beat: remember it, take its report, and answer the sweep to start, null when none. */
    public Sweep forLoop(UUID projectId, String machine, String target, List<String> accepts, Report report,
            Instant now) {
        if (target == null || accepts == null || !accepts.contains(LOOP_CAPABILITY)) {
            runners.loopGone(projectId, machine);
            return null;
        }
        runners.loopBeat(projectId, machine, target, now);
        settle(projectId, now);
        if (report != null) {
            take(projectId, machine, report, now);
        }
        return requests.pending(projectId).stream()
                .filter(r -> r.state() == State.QUEUED && r.branch().equals(target)).findFirst()
                .map(r -> new Sweep(r.id(), r.branch())).orElse(null);
    }

    /** A window's wait: the oldest queued request no online loop owns, not yet claimed. */
    public Optional<Sweep> forWindow(UUID projectId, String session, Instant now) {
        runners.windowSeen(projectId, session, now);
        settle(projectId, now);
        return requests.pending(projectId).stream()
                .filter(r -> r.state() == State.QUEUED && !runners.owned(projectId, r.branch(), now)).findFirst()
                .map(r -> new Sweep(r.id(), r.branch()));
    }

    /** The window confirms it printed the sweep: it becomes the runner. False when it was taken or is gone. */
    public boolean confirm(UUID projectId, String session, UUID requestId, Instant now) {
        return requests.claim(projectId, requestId, RunnerKind.WINDOW, session, now);
    }

    /** Fails what time and a vanished runner made stale; cheap, and run before every read of the requests. */
    void settle(UUID projectId, Instant now) {
        requests.expire(projectId, now.minus(SweepRunners.QUEUED_CEILING), now.minus(SweepRunners.RUNNING_CEILING),
                now);
        for (SystemaSweepRequest r : requests.pending(projectId)) {
            if (r.state() == State.RUNNING && r.runnerKind() == RunnerKind.LOOP
                    && !runners.loopOnline(projectId, r.runnerRef(), now)) {
                requests.failRunning(projectId, RunnerKind.LOOP, r.runnerRef(), "runner went away", now);
            }
        }
    }

    private void take(UUID projectId, String machine, Report report, Instant now) {
        if (report.requestId() == null) {
            return;
        }
        if ("running".equals(report.state())) {
            requests.claim(projectId, report.requestId(), RunnerKind.LOOP, machine, now);
        } else if ("failed".equals(report.state())) {
            requests.fail(projectId, report.requestId(), report.reason(), now);
        }
    }
}
