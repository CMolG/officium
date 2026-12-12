package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.SessionStart;
import com.javadaba.contexts.officium.domain.StartAlarm;
import com.javadaba.contexts.officium.domain.StartContextCanary;
import com.javadaba.contexts.officium.domain.ports.StartContextRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * card://JAVA-1854: stores the start context a session report carries and runs the canary on its key
 * (project, machine, kind). A report with no start stores nothing and raises nothing; a repeated report of the
 * same session replaces its row, so it never counts twice.
 */
@ApplicationScoped
public class StartContextRecorder {

    static final String UNKNOWN = "unknown";
    private static final int HISTORY = 100;
    private static final int MAX_TEXT = 100;
    private static final int MAX_TOOLS = 50;

    private final StartContextRepository starts;
    private final CanaryCardDesk desk;
    private final Clock clock;

    @Inject
    public StartContextRecorder(StartContextRepository starts, CanaryCardDesk desk) {
        this.starts = starts;
        this.desk = desk;
        this.clock = Clock.systemUTC();
    }

    /** What the harness read from the transcript's first model call and request shape ({@code tools} may be null). */
    public record Start(String clientVersion, String model, long inputTokens, long cacheReadTokens,
            long cacheWrite5mTokens, long cacheWrite1hTokens, List<SessionStart.ToolSurface> tools) {
    }

    /** Stores the session's start, runs the canary on its key and returns the alarm this report raised, if any. */
    public Optional<StartAlarm> record(UUID accountId, String session, UUID projectId, String machine,
            Boolean attended, String kind, Instant startedAt, Start start) {
        if (start == null) {
            return Optional.empty();
        }
        requireValid(start);
        String where = machine == null || machine.isBlank() ? UNKNOWN : machine.strip();
        String sessionKind = kind != null ? kind : Boolean.TRUE.equals(attended) ? "interactive" : "loop";
        starts.upsert(new SessionStart(projectId, accountId + ":" + session, where, sessionKind,
                start.clientVersion(), start.model(), start.inputTokens(), start.cacheReadTokens(),
                start.cacheWrite5mTokens(), start.cacheWrite1hTokens(), start.tools(), startedAt));
        Instant now = Instant.now(clock);
        Instant lastJump = starts.lastAlarm(projectId, where, sessionKind).map(a -> a.alarm().jumpStart())
                .orElse(null);
        List<StartContextCanary.Start> history = starts.list(projectId, where, sessionKind, Instant.EPOCH,
                now.plusSeconds(1), HISTORY).stream()
                .map(s -> new StartContextCanary.Start(s.startedAt(), s.clientVersion(), s.totalTokens()))
                .toList();
        return StartContextCanary.check(history, lastJump, now).map(alarm -> {
            StartAlarm raised = new StartAlarm(UUID.randomUUID(), projectId, where, sessionKind, now, alarm,
                    desk.raise(projectId, where, sessionKind, alarm));
            starts.insertAlarm(raised);
            return raised;
        });
    }

    /**
     * Refuses a malformed start; null passes. A report checks it before it writes anything (card://JAVA-2843): checked
     * only here, a refused start had already advanced the session's report number and replaced its entries.
     */
    public static void requireValid(Start start) {
        if (start == null) {
            return;
        }
        boolean invalid = start.clientVersion() == null || start.clientVersion().isBlank()
                || start.clientVersion().length() > MAX_TEXT
                || (start.model() != null && start.model().length() > MAX_TEXT)
                || (start.tools() != null && (start.tools().size() > MAX_TOOLS || start.tools().stream()
                        .anyMatch(t -> t.server() == null || t.server().length() > MAX_TEXT)));
        if (invalid) {
            throw OfficiumException.badRequest("invalid_usage", "start needs a clientVersion; texts are at most "
                    + MAX_TEXT + " characters and tools at most " + MAX_TOOLS);
        }
    }
}
