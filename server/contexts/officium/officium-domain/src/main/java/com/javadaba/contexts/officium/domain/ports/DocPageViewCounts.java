package com.javadaba.contexts.officium.domain.ports;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Anonymous daily counts of a page's opens (JAVA-810): per page and UTC day, how many opens and how
 * many people. No account id is ever stored, so a database read cannot say who opened what.
 */
public interface DocPageViewCounts {

    record Day(LocalDate day, int views, int readers) {
    }

    /** Adds one open to the page's count for {@code day}; {@code newReader} adds one reader as well. */
    void count(UUID projectId, UUID pageId, LocalDate day, boolean newReader);

    /** The page's counted days from {@code from} on, oldest first; days with no open are absent. */
    List<Day> days(UUID pageId, LocalDate from);

    /** The first day anything was counted in {@code projectId}: where its figures start, or null before the first count. */
    LocalDate firstCountedDay(UUID projectId);

    /** Deletes every count from before {@code cutoff}, in every project. */
    void deleteBefore(LocalDate cutoff);
}
