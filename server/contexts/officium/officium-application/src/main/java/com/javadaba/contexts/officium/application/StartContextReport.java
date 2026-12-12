package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.SessionStart;
import com.javadaba.contexts.officium.domain.StartAlarm;
import com.javadaba.contexts.officium.domain.ports.StartContextRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * card://JAVA-1854: the read side of the context canary. The sessions of a window (newest first, at most
 * {@value #LIMIT}), the median start context per (machine, kind) over them, and the alarms raised in it. The default
 * window is the last 30 days.
 */
@ApplicationScoped
public class StartContextReport {

    static final int LIMIT = 200;
    private static final Duration DEFAULT_WINDOW = Duration.ofDays(30);

    private final ProjectAccessGuard guard;
    private final StartContextRepository starts;
    private final Clock clock;

    @Inject
    public StartContextReport(ProjectAccessGuard guard, StartContextRepository starts) {
        this.guard = guard;
        this.starts = starts;
        this.clock = Clock.systemUTC();
    }

    /** {@code from} and {@code to} are inclusive dates (UTC); null for the last 30 days. */
    public View view(UUID accountId, UUID projectId, String machine, String kind, LocalDate from, LocalDate to) {
        guard.requireAccess(projectId, accountId);
        Instant now = Instant.now(clock);
        Instant end = to == null ? now.plusSeconds(1) : to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant start = from == null ? end.minus(DEFAULT_WINDOW) : from.atStartOfDay().toInstant(ZoneOffset.UTC);
        List<SessionStart> sessions = starts.list(projectId, machine, kind, start, end, LIMIT);
        Map<String, List<SessionStart>> byKey = new LinkedHashMap<>();
        sessions.forEach(s -> byKey.computeIfAbsent(s.machine() + "/" + s.kind(), k -> new java.util.ArrayList<>())
                .add(s));
        List<Baseline> baselines = byKey.values().stream().map(StartContextReport::baseline).toList();
        return new View(sessions, baselines, starts.alarms(projectId, machine, kind, start, end));
    }

    private static Baseline baseline(List<SessionStart> key) {
        List<Long> totals = key.stream().map(SessionStart::totalTokens).sorted(Comparator.naturalOrder()).toList();
        SessionStart newest = key.get(0);
        return new Baseline(newest.machine(), newest.kind(), key.size(), totals.get(totals.size() / 2),
                newest.clientVersion());
    }

    /** The median start context of a key's sessions in the window, and the client version of its newest one. */
    public record Baseline(String machine, String kind, int sessions, long medianTokens, String newestVersion) {
    }

    public record View(List<SessionStart> sessions, List<Baseline> baselines, List<StartAlarm> alarms) {
    }
}
