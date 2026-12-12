package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Away;
import com.javadaba.contexts.officium.domain.ports.AwayRepository;
import com.javadaba.contexts.officium.domain.ports.SprintRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Optional;
import java.util.UUID;

/**
 * A person's away mode and what the projects home says about it (card://JAVA-2394, board 9.04). Away changes what
 * the home shows the person, never what an agent does. The record ends by itself on its date (no job: {@link Away}
 * compares with today), the return note is the board's own definitions over the away window (deliveries by
 * {@code DeliveryFlow}, waiting by {@link HomeMetricsService}), and it is handed over one time. "Leaving next" lists
 * only dates stored on upcoming sprints.
 */
@ApplicationScoped
public class AwayService {

    private final AwayRepository away;
    private final HomeMetricsService home;
    private final ProjectService projects;
    private final SprintRepository sprints;
    private final Clock clock;

    @Inject
    public AwayService(AwayRepository away, HomeMetricsService home, ProjectService projects,
            SprintRepository sprints) {
        this(away, home, projects, sprints, Clock.systemUTC());
    }

    AwayService(AwayRepository away, HomeMetricsService home, ProjectService projects, SprintRepository sprints,
            Clock clock) {
        this.away = away;
        this.home = home;
        this.projects = projects;
        this.sprints = sprints;
        this.clock = clock;
    }

    /** {@code until} is null when the person is not away (never set, cleared, or the date came). */
    public record Status(LocalDate until, Instant since) {
    }

    /** The return note: deliveries and unresolved work that arrived during the away period. */
    public record Summary(Instant since, Instant until, int delivered, int deliveredByAgents, int waitingOnYou,
            int waitingForReview) {
    }

    /** One stored sprint end date across the caller's projects. */
    public record Leaving(String kind, UUID projectId, String projectName, String title, LocalDate date, String state,
            UUID sprintId) {
    }

    public Status status(UUID accountId) {
        return away.find(accountId).filter(a -> a.activeOn(today())).map(a -> new Status(a.until(), a.since()))
                .orElse(new Status(null, null));
    }

    public Status set(UUID accountId, LocalDate until) {
        Away.requireFuture(until, today());
        away.start(accountId, until, Instant.now(clock));
        return status(accountId);
    }

    public Status clear(UUID accountId) {
        away.end(accountId, Instant.now(clock));
        return status(accountId);
    }

    /** The note owed after an away period, or empty. Reading it marks it seen: it is never handed over twice. */
    public Optional<Summary> summary(UUID accountId) {
        return away.find(accountId).filter(period -> period.summaryPending(today())).flatMap(period -> {
            Summary summary = AwayRules.summary(period, home.awayFacts(accountId, period.since(), period.windowEnd()));
            return away.markSeen(accountId, period, Instant.now(clock)) ? Optional.of(summary) : Optional.empty();
        });
    }

    public List<Leaving> leavingNext(UUID accountId) {
        Map<UUID, String> names = projects.list(accountId, null, false, false).stream()
                .collect(Collectors.toMap(ProjectView::id, ProjectView::name));
        return sprints.upcomingEnds(names.keySet(), today()).stream()
                .map(s -> new Leaving("sprint-end", s.projectId(), names.get(s.projectId()), s.name(), s.endDate(),
                        s.state().wire(), s.id()))
                .sorted(Comparator.comparing(Leaving::date).thenComparing(Leaving::projectName)
                        .thenComparing(Leaving::title).thenComparing(Leaving::projectId))
                .toList();
    }

    private LocalDate today() {
        return Instant.now(clock).atZone(ZoneOffset.UTC).toLocalDate();
    }
}
