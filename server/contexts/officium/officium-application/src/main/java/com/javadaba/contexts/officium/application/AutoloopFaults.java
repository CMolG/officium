package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The environment faults a machine's watcher reports (card://JAVA-2233): what broke, how far its repair ladder got and
 * since when. A machine whose WSL hung cannot beat, so a fault stands on its own, per account, project and machine;
 * a {@code recovered} report clears it, and one nobody renewed for an hour is forgotten (the watcher died or repaired
 * it). Every field is checked against a closed list.
 */
final class AutoloopFaults {

    /** {@code rung} is null before the first one runs. */
    public record FaultView(String kind, String phase, String rung, Instant since) {
    }

    private record Key(UUID accountId, UUID projectId, String machine) {
    }

    private record Fault(FaultView view, Instant reportedAt) {
    }

    static final Duration FORGET_AFTER = Duration.ofHours(1);
    static final int MAX_FAULTS = 20;
    static final Set<String> KINDS = Set.of("wsl-hung", "loop-stalled", "docker-down", "dev-api-down");
    static final Set<String> PHASES = Set.of("open", "recovering", "recovered", "gave-up");
    static final Set<String> RUNGS = Set.of("stop-loop", "wsl-shutdown", "reset-service", "restore");

    private final Map<Key, Fault> faults = new ConcurrentHashMap<>();

    /** Records a report, the machine already validated; {@code since} is epoch milliseconds, now when absent. */
    void report(UUID accountId, UUID projectId, String machine, String kind, String phase, String rung, Long since,
            Instant now) {
        if (kind == null || !KINDS.contains(kind) || phase == null || !PHASES.contains(phase)
                || rung != null && !RUNGS.contains(rung)) {
            throw OfficiumException.badRequest("invalid_autoloop_fault",
                    "A fault names a known kind, phase and rung: " + KINDS + " " + PHASES + " " + RUNGS);
        }
        Key key = new Key(accountId, projectId, machine);
        if ("recovered".equals(phase)) {
            faults.remove(key);
            return;
        }
        faults.entrySet().removeIf(e -> e.getValue().reportedAt().plus(FORGET_AFTER).isBefore(now));
        if (!faults.containsKey(key) && faults.keySet().stream().filter(k -> k.accountId().equals(accountId))
                .count() >= MAX_FAULTS) {
            throw OfficiumException.conflict("too_many_autoloops",
                    "An account keeps at most " + MAX_FAULTS + " machine faults");
        }
        Instant began = since == null || since <= 0 || since > now.toEpochMilli() ? now : Instant.ofEpochMilli(since);
        faults.put(key, new Fault(new FaultView(kind, phase, rung, began), now));
    }

    /** The fault standing on a machine now, null when none. */
    FaultView of(UUID accountId, UUID projectId, String machine, Instant now) {
        Fault fault = faults.get(new Key(accountId, projectId, machine));
        return fault == null || fault.reportedAt().plus(FORGET_AFTER).isBefore(now) ? null : fault.view();
    }

    /** The machines of a project with a standing fault. */
    Set<String> machines(UUID accountId, UUID projectId, Instant now) {
        return faults.keySet().stream()
                .filter(k -> k.accountId().equals(accountId) && k.projectId().equals(projectId))
                .filter(k -> of(accountId, projectId, k.machine(), now) != null)
                .map(Key::machine).collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new));
    }
}
