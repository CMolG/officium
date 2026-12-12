package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;

/**
 * A person marked away until a date (JAVA-2394). Per account, not per project, and Officium's own: it changes what
 * the projects home says, never what an agent does. They are back on {@code until} itself, so the record ends by
 * itself that day with nobody running anything; clearing it earlier sets {@code endedAt}. Once it has ended, the
 * home sums up the window ({@code since} to {@link #windowEnd()}) one time: {@code summarySeenAt} says it did.
 */
public record Away(LocalDate until, Instant since, Instant endedAt, Instant summarySeenAt) {

    public Away {
        Objects.requireNonNull(until, "until");
        Objects.requireNonNull(since, "since");
    }

    /** True from the moment it is set until the day it names starts, or until it is cleared. */
    public boolean activeOn(LocalDate today) {
        return endedAt == null && today.isBefore(until);
    }

    /** When the away period ended: the clearing, or the start of the day it named. */
    public Instant windowEnd() {
        Instant planned = until.atStartOfDay(ZoneOffset.UTC).toInstant();
        return endedAt != null && endedAt.isBefore(planned) ? endedAt : planned;
    }

    /** An ended period whose summary nobody has been shown yet. */
    public boolean summaryPending(LocalDate today) {
        return !activeOn(today) && summarySeenAt == null;
    }

    /** What a person may ask for: today or later is "away until"; yesterday is nothing. */
    public static void requireFuture(LocalDate until, LocalDate today) {
        if (until == null || !until.isAfter(today)) {
            throw OfficiumException.badRequest("away_until_invalid",
                    "Away until needs a date after today, so you are back on that day");
        }
    }
}
