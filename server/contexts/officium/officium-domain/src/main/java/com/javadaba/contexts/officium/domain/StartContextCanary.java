package com.javadaba.contexts.officium.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * card://JAVA-1854: the rule that says a session's start context jumped. Pure: sessions in, at most one
 * alarm out.
 *
 * <p>Baseline: the median total of the newest {@value #BASELINE_MAX} sessions older than the window, within
 * {@value #BASELINE_DAYS} days, and never before the start of the jump the last alarm named; with fewer than
 * {@value #BASELINE_MIN} there is none and nothing fires. Window: the {@value #WINDOW} newest sessions.
 * Alarm: the window's median exceeds the baseline by more than {@value #GROWTH_PERCENT}% and by at least
 * {@value #GROWTH_MIN_TOKENS} tokens. After an alarm the baseline restarts at the jump, so one jump raises one alarm
 * and the sessions after it become the new baseline once {@value #BASELINE_MIN} exist. Only growth alarms.
 */
public final class StartContextCanary {

    public static final int WINDOW = 3;
    public static final int BASELINE_MIN = 5;
    public static final int BASELINE_MAX = 20;
    public static final int BASELINE_DAYS = 14;
    public static final int GROWTH_PERCENT = 25;
    public static final long GROWTH_MIN_TOKENS = 15_000;

    private StartContextCanary() {
    }

    /** One session's start: when, its client version (null when unknown) and its total start context. */
    public record Start(Instant at, String clientVersion, long totalTokens) {
    }

    /** The jump: the two medians, the versions only the baseline had, and the ones only the window has. */
    public record Alarm(Instant jumpStart, long baselineTokens, long windowTokens, List<String> fromVersions,
            List<String> toVersions) {

        public String cause() {
            String change = toVersions.isEmpty()
                    ? "client unchanged: harness, MCP or prompt change"
                    : "client " + String.join(", ", fromVersions) + " -> " + String.join(", ", toVersions);
            return "Start context grew from " + baselineTokens + " to " + windowTokens + " tokens (" + change + ")";
        }
    }

    /**
     * @param sessions a key's sessions, any order
     * @param lastJumpStart the start of the jump the key's newest alarm named, or null
     */
    public static Optional<Alarm> check(List<Start> sessions, Instant lastJumpStart, Instant now) {
        List<Start> newestFirst = sessions.stream().sorted(Comparator.comparing(Start::at).reversed()).toList();
        if (newestFirst.size() < WINDOW) {
            return Optional.empty();
        }
        List<Start> window = newestFirst.subList(0, WINDOW);
        Instant oldestWindow = window.get(WINDOW - 1).at();
        Instant since = now.minus(Duration.ofDays(BASELINE_DAYS));
        List<Start> baseline = newestFirst.stream().skip(WINDOW)
                .filter(s -> !s.at().isAfter(oldestWindow) && !s.at().isBefore(since)
                        && (lastJumpStart == null || !s.at().isBefore(lastJumpStart)))
                .limit(BASELINE_MAX).toList();
        if (baseline.size() < BASELINE_MIN) {
            return Optional.empty();
        }
        long base = median(baseline);
        long now3 = median(window);
        if (now3 - base < GROWTH_MIN_TOKENS || now3 * 100 <= base * (100 + GROWTH_PERCENT)) {
            return Optional.empty();
        }
        List<String> before = versions(baseline);
        List<String> after = versions(window);
        List<String> added = after.stream().filter(v -> !before.contains(v)).toList();
        return Optional.of(new Alarm(oldestWindow, base, now3, added.isEmpty() ? List.of() : before, added));
    }

    private static List<String> versions(List<Start> sessions) {
        return sessions.stream().map(Start::clientVersion).filter(v -> v != null && !v.isBlank()).distinct().sorted()
                .toList();
    }

    private static long median(List<Start> sessions) {
        List<Long> sorted = sessions.stream().map(Start::totalTokens).sorted().toList();
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
    }
}
