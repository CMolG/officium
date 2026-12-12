package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocInsights;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import com.javadaba.contexts.officium.domain.ports.DocPageViewCounts;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Page insights (JAVA-810, contract §8.21): anonymous daily counts of the app's opens of a page. Counts
 * only, never names: reading history is the caller's alone, so a figure shows only where three or more
 * people can read the docs, and the API refuses to answer with one otherwise.
 */
@ApplicationScoped
public class DocInsightsService {

    private static final Logger LOG = Logger.getLogger(DocInsightsService.class.getName());

    /** One counted day; days with no open are filled with zeros. */
    public record DayCount(LocalDate day, int views, int readers) {
    }

    /**
     * The answer. {@code available} false: the project is too small and every figure is absent
     * ({@code days} empty, totals {@code null}).
     */
    public record Insights(boolean available, String reason, LocalDate from, LocalDate to, LocalDate countingSince,
            Integer views, Integer readers, List<DayCount> days) {
    }

    private final DocPageRepository pages;
    private final DocPageViewCounts counts;
    private final ProjectAccessGuard guard;
    private final Clock clock;
    /** The UTC day the table was last trimmed on by this process: a table-wide delete once a day, not on every open. */
    private final AtomicReference<LocalDate> trimmedOn = new AtomicReference<>();

    @Inject
    public DocInsightsService(DocPageRepository pages, DocPageViewCounts counts, ProjectAccessGuard guard) {
        this(pages, counts, guard, Clock.systemUTC());
    }

    DocInsightsService(DocPageRepository pages, DocPageViewCounts counts, ProjectAccessGuard guard, Clock clock) {
        this.pages = pages;
        this.counts = counts;
        this.guard = guard;
        this.clock = clock;
    }

    /**
     * Counts one open by the app, and drops the days past the window once per UTC day. A failure is logged and swallowed:
     * opening a page never fails because of counting.
     */
    public void count(UUID projectId, UUID pageId, Instant previousView, Instant at) {
        try {
            LocalDate day = DocInsights.dayOf(at);
            counts.count(projectId, pageId, day, DocInsights.newReaderOn(previousView, day));
            if (!day.equals(trimmedOn.getAndSet(day))) {
                counts.deleteBefore(DocInsights.windowStart(day));
            }
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "officium.doc_view_count_failed page=" + pageId, ex);
        }
    }

    /** The page's last 30 days, with the same not-found as reading the page for one the caller cannot read. */
    public Insights read(UUID accountId, UUID projectId, String path) {
        guard.requireAccess(projectId, accountId);
        String normalized = DocPage.normalizePath(path);
        DocPage page = DocPage.isBuiltin(normalized)
                ? null
                : pages.find(projectId, normalized).filter(found -> found.visibleTo(accountId)).orElse(null);
        if (page == null) {
            throw OfficiumException.notFound("doc_not_found", "No such page");
        }
        LocalDate to = DocInsights.dayOf(Instant.now(clock));
        LocalDate from = DocInsights.windowStart(to);
        if (!DocInsights.enoughReaders(guard.readerCount(projectId))) {
            return new Insights(false, "small-project", from, to, null, null, null, List.of());
        }
        Map<LocalDate, DocPageViewCounts.Day> counted = new HashMap<>();
        counts.days(page.id(), from).forEach(day -> counted.put(day.day(), day));
        List<DayCount> days = new ArrayList<>();
        int views = 0;
        int readers = 0;
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            DocPageViewCounts.Day found = counted.get(day);
            DayCount count = found == null
                    ? new DayCount(day, 0, 0)
                    : new DayCount(day, found.views(), found.readers());
            views += count.views();
            readers += count.readers();
            days.add(count);
        }
        LocalDate first = counts.firstCountedDay(projectId);
        LocalDate since = first == null ? to : first;
        return new Insights(true, null, from, to, since.isAfter(from) ? since : null, views, readers,
                days);
    }
}
