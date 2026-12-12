package com.javadaba.contexts.officium.application;

import jakarta.enterprise.context.ApplicationScoped;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who could run a Systema sweep right now (card://JAVA-1615): the autoloops that beat naming a control branch and
 * saying they take sweeps, and the agent windows whose waiter asked for one. Kept in memory like the loops and windows
 * themselves: a restart forgets them until the next beat or the next wait, seconds later.
 */
@ApplicationScoped
public class SweepRunners {

    /** Three missed beats at the supervisor's 20 s, the same bar as {@link AutoloopService#OFFLINE_AFTER}. */
    static final Duration LOOP_ONLINE = Duration.ofSeconds(90);
    /** A waiter long-polls for under a minute; a window quiet for two is gone. */
    static final Duration WINDOW_ONLINE = Duration.ofMinutes(2);
    /** A sweep running this long is given up on, whoever runs it. */
    static final Duration RUNNING_CEILING = Duration.ofMinutes(60);
    /** A request nobody takes in this long is given up on. */
    static final Duration QUEUED_CEILING = Duration.ofMinutes(10);

    private record Loop(String target, Instant at) {
    }

    private final Map<String, Loop> loops = new ConcurrentHashMap<>();
    private final Map<String, Instant> windows = new ConcurrentHashMap<>();

    void loopBeat(UUID projectId, String machine, String target, Instant now) {
        loops.put(projectId + "|" + machine, new Loop(target, now));
    }

    void loopGone(UUID projectId, String machine) {
        loops.remove(projectId + "|" + machine);
    }

    void windowSeen(UUID projectId, String session, Instant now) {
        windows.put(projectId + "|" + session, now);
    }

    boolean loopOnline(UUID projectId, String machine, Instant now) {
        Loop loop = loops.get(projectId + "|" + machine);
        return loop != null && !loop.at().plus(LOOP_ONLINE).isBefore(now);
    }

    /** The control branches an online loop of the project is on, sorted. */
    List<String> loopBranches(UUID projectId, Instant now) {
        return loops.entrySet().stream().filter(e -> e.getKey().startsWith(projectId + "|"))
                .filter(e -> !e.getValue().at().plus(LOOP_ONLINE).isBefore(now)).map(e -> e.getValue().target())
                .distinct().sorted().toList();
    }

    boolean owned(UUID projectId, String branch, Instant now) {
        return loopBranches(projectId, now).contains(branch);
    }

    int windows(UUID projectId, Instant now) {
        windows.values().removeIf(at -> at.plus(WINDOW_ONLINE.multipliedBy(30)).isBefore(now));
        return (int) windows.entrySet().stream().filter(e -> e.getKey().startsWith(projectId + "|"))
                .filter(e -> !e.getValue().plus(WINDOW_ONLINE).isBefore(now)).count();
    }
}
