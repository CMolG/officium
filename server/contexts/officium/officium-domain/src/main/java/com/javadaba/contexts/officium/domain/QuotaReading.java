package com.javadaba.contexts.officium.domain;

import java.time.Instant;

/**
 * One reading of the account's plan limits (card://JAVA-1845): the five-hour and seven-day utilization, in percent,
 * and when each window resets. Readings are account-wide, so a session's own before/after is never its share.
 * Either window may be unread (null).
 */
public record QuotaReading(Instant at, Double fiveHourPct, Instant fiveHourResetsAt, Double sevenDayPct,
        Instant sevenDayResetsAt) {

    public QuotaReading {
        if (at == null) {
            throw new IllegalArgumentException("a reading has a time");
        }
        requirePercent(fiveHourPct);
        requirePercent(sevenDayPct);
    }

    private static void requirePercent(Double value) {
        if (value != null && (value.isNaN() || value < 0 || value > 100)) {
            throw new IllegalArgumentException("a utilization is 0 to 100");
        }
    }
}
