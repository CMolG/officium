package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Page insights (JAVA-810): how often a page was opened over the last {@link #WINDOW_DAYS} days, as
 * anonymous daily counts. The window and the minimum group live here, pure, so the service and the
 * tests share one rule.
 */
public final class DocInsights {

    /** How many UTC days the figures cover, today included. */
    public static final int WINDOW_DAYS = 30;

    /** Figures show only where at least this many people can read the docs, so nobody can work out who read what. */
    public static final int MIN_READERS = 3;

    private DocInsights() {
    }

    /** The UTC day an instant falls on: the unit counts are kept by. */
    public static LocalDate dayOf(Instant at) {
        return at.atOffset(ZoneOffset.UTC).toLocalDate();
    }

    /** The first day of the window that ends on {@code today}. */
    public static LocalDate windowStart(LocalDate today) {
        return today.minusDays(WINDOW_DAYS - 1L);
    }

    /** Whether the project is big enough to show figures. */
    public static boolean enoughReaders(int readers) {
        return readers >= MIN_READERS;
    }

    /** A person is a new reader of the page for a day when they had not opened it since that day began. */
    public static boolean newReaderOn(Instant previousView, LocalDate day) {
        return previousView == null || dayOf(previousView).isBefore(day);
    }
}
