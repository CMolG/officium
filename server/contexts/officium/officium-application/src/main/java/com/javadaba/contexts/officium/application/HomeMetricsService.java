package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Project;
import com.javadaba.contexts.officium.domain.ports.HomeFacts;
import com.javadaba.contexts.officium.domain.ports.ProjectRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

/** The two home reads share DeliveryFlow arithmetic and batch only the caller's visible projects. */
@ApplicationScoped
public class HomeMetricsService {
    private final ProjectRepository projects;
    private final HomeFacts facts;
    private final AgentWorkService work;
    private final Clock clock;

    @Inject
    public HomeMetricsService(ProjectRepository projects, HomeFacts facts, AgentWorkService work) {
        this(projects, facts, work, Clock.systemUTC());
    }
    HomeMetricsService(ProjectRepository projects, HomeFacts facts, AgentWorkService work, Clock clock) {
        this.projects = projects;
        this.facts = facts;
        this.work = work;
        this.clock = clock;
    }
    public record HomeFigures(Integer doneThisWeek, Integer doneLastWeek, Double cycleTimeDays, Integer agentShare,
            Double hoursThisSprint, int waitingOnYou) {
    }
    public record Glance(Integer sprintPercent, int working, int doing, int review) {
    }

    public HomeFigures figures(UUID accountId) {
        Instant now = clock.instant();
        return HomeMetricsRules
                .figures(factsOf(accountId, now.minus(Duration.ofDays(HomeMetricsRules.CYCLE_WINDOW_DAYS))), now);
    }
    List<HomeMetricsRules.ProjectFacts> factsOf(UUID accountId) {
        return factsOf(accountId, Instant.EPOCH);
    }
    private List<HomeMetricsRules.ProjectFacts> factsOf(UUID accountId, Instant cutoff) {
        List<UUID> ids = visibleIds(accountId);
        if (ids.isEmpty())
            return List.of();
        var moves = facts.movesOfCardsMovedSince(ids, cutoff);
        var hours = facts.activeSprintHours(ids, clock.instant().atZone(ZoneOffset.UTC).toLocalDate());
        var waiting = facts.waitingCardIds(ids, accountId);
        var live = moves.stream().map(m -> m.cardId()).collect(Collectors.toSet());
        Double total = hours.isEmpty() ? null : hours.values().stream().mapToDouble(Double::doubleValue).sum();
        return List.of(new HomeMetricsRules.ProjectFacts(live, moves, total, waiting));
    }
    HomeFacts.AwayFacts awayFacts(UUID accountId, Instant since, Instant until) {
        return facts.awayFacts(visibleIds(accountId), accountId, since, until);
    }
    public Map<UUID, Glance> glances(UUID accountId) {
        List<UUID> ids = visibleIds(accountId);
        if (ids.isEmpty())
            return Map.of();
        var counts = facts.glanceCounts(ids);
        AgentWorkBoard working = work.board();
        Map<UUID, Glance> result = new LinkedHashMap<>();
        for (UUID id : ids) {
            var count = counts.getOrDefault(id, new HomeFacts.GlanceCounts(0, 0, 0, 0));
            result.put(id, HomeMetricsRules.glance(count, working.active(id).size()));
        }
        return result;
    }
    private List<UUID> visibleIds(UUID accountId) {
        return projects.listForAccount(accountId, null, false, false).stream().map(Project::id).toList();
    }
}
