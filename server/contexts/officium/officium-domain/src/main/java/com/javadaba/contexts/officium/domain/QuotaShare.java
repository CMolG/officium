package com.javadaba.contexts.officium.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * An account's quota use laid on the work that happened while it grew (card://JAVA-1845). The plan is shared by every
 * session of the account, so a session's own before/after is never its share: the account's readings form one timeline,
 * and each increase between two readings of the same window goes to the items that overlap it, by list-price value,
 * "apportioned by list-price value". That is a method, not a claim about how the plan weighs cached tokens.
 *
 * <p>An increase nobody was working during, or one that cannot be measured, goes to {@code notRead}: a reset between
 * two readings counts what the new window holds, and a missing side counts nothing. The card shares, the overhead and
 * {@code notRead} always add up to {@code total}.
 */
public final class QuotaShare {

    public static final String UNKNOWN_KIND = "(unknown)";

    /** Work over {@code [start, end)}: a card's ({@code cardId}) or overhead's (null), worth {@code value} at list price. */
    public record Item(UUID cardId, String kind, Instant start, Instant end, double value) {
    }

    /** Percentage points of each window. */
    public record Share(double fiveHour, double sevenDay) {

        static final Share ZERO = new Share(0, 0);

        public Share plus(Share other) {
            return new Share(fiveHour + other.fiveHour, sevenDay + other.sevenDay);
        }

        Share scaled(double factor) {
            return new Share(fiveHour * factor, sevenDay * factor);
        }
    }

    public record Result(Map<UUID, Share> byCard, Map<String, Share> byKind, Share overhead, Share notRead,
            Share total) {
    }

    private QuotaShare() {
    }

    public static Result of(List<QuotaReading> readings, List<Item> items) {
        List<QuotaReading> timeline = readings.stream().sorted(Comparator.comparing(QuotaReading::at)).toList();
        Map<UUID, Share> byCard = new HashMap<>();
        Map<String, Share> byKind = new TreeMap<>();
        Share overhead = Share.ZERO;
        Share notRead = Share.ZERO;
        Share total = Share.ZERO;
        for (int i = 1; i < timeline.size(); i++) {
            QuotaReading from = timeline.get(i - 1);
            QuotaReading to = timeline.get(i);
            Share unread = new Share(unmeasured(from.fiveHourPct(), from.fiveHourResetsAt(), to.fiveHourPct(),
                    to.fiveHourResetsAt()),
                    unmeasured(from.sevenDayPct(), from.sevenDayResetsAt(), to.sevenDayPct(),
                            to.sevenDayResetsAt()));
            Share measured = new Share(grown(from.fiveHourPct(), from.fiveHourResetsAt(), to.fiveHourPct(),
                    to.fiveHourResetsAt()),
                    grown(from.sevenDayPct(), from.sevenDayResetsAt(), to.sevenDayPct(),
                            to.sevenDayResetsAt()));
            total = total.plus(unread).plus(measured);
            notRead = notRead.plus(unread);
            List<Item> overlapping = items.stream().filter(item -> overlap(item, from.at(), to.at()) > 0).toList();
            double weight = overlapping.stream().mapToDouble(item -> valueIn(item, from.at(), to.at())).sum();
            if (weight <= 0) {
                notRead = notRead.plus(measured);
                continue;
            }
            for (Item item : overlapping) {
                Share part = measured.scaled(valueIn(item, from.at(), to.at()) / weight);
                String kind = item.kind() == null ? UNKNOWN_KIND : item.kind();
                byKind.merge(kind, part, Share::plus);
                if (item.cardId() == null) {
                    overhead = overhead.plus(part);
                } else {
                    byCard.merge(item.cardId(), part, Share::plus);
                }
            }
        }
        return new Result(byCard, byKind, overhead, notRead, total);
    }

    /** The increase of one window between two readings, when both sides name the same window. */
    private static double grown(Double before, Instant beforeResets, Double after, Instant afterResets) {
        if (before == null || after == null || !sameWindow(beforeResets, afterResets)) {
            return 0;
        }
        return Math.max(0, after - before);
    }

    /** What a window held after a reset: the readings cannot say who used it. */
    private static double unmeasured(Double before, Instant beforeResets, Double after, Instant afterResets) {
        if (before == null || after == null || sameWindow(beforeResets, afterResets)) {
            return 0;
        }
        return after;
    }

    private static boolean sameWindow(Instant a, Instant b) {
        return a == null ? b == null : a.equals(b);
    }

    private static double overlap(Item item, Instant from, Instant to) {
        Instant start = item.start().isAfter(from) ? item.start() : from;
        Instant end = item.end().isBefore(to) ? item.end() : to;
        return Math.max(0, Duration.between(start, end).toMillis());
    }

    /** The item's value that fell inside the interval, its value spread evenly over its own span. */
    private static double valueIn(Item item, Instant from, Instant to) {
        long own = Duration.between(item.start(), item.end()).toMillis();
        return own <= 0 ? 0 : item.value() * overlap(item, from, to) / own;
    }
}
