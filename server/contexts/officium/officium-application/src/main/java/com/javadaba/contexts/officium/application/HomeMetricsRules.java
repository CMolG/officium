package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.application.HomeMetricsService.Glance;
import com.javadaba.contexts.officium.application.HomeMetricsService.HomeFigures;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.DeliveryFlow;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The arithmetic of the projects home (card://JAVA-1927), pure: the service gathers {@link ProjectFacts}. */
final class HomeMetricsRules {

    static final int CYCLE_WINDOW_DAYS = 30;

    private HomeMetricsRules() {
    }

    /** One project's facts: its live cards, its moves, the hours of its active sprint (null with none) and the
     *  ids of the cards waiting on a person. */
    record ProjectFacts(Set<UUID> liveCards, List<DeliveryFlow.Move> moves, Double sprintHours, Set<UUID> waiting) {
    }

    static HomeFigures figures(List<ProjectFacts> projects, Instant now) {
        Instant weekStart = now.minus(Duration.ofDays(7));
        Instant previousStart = now.minus(Duration.ofDays(14));
        Instant cycleStart = now.minus(Duration.ofDays(CYCLE_WINDOW_DAYS));
        int thisWeek = 0;
        int lastWeek = 0;
        int byAgents = 0;
        double hours = 0;
        boolean anySprint = false;
        List<Double> cycles = new ArrayList<>();
        Set<UUID> waiting = new HashSet<>();
        for (ProjectFacts project : projects) {
            Set<UUID> live = project.liveCards();
            for (DeliveryFlow.Delivery delivery : DeliveryFlow.deliveries(project.moves())) {
                if (!live.contains(delivery.cardId())) {
                    continue;
                }
                if (!delivery.deliveredAt().isBefore(weekStart)) {
                    thisWeek++;
                    byAgents += delivery.by() != null && delivery.by().kind() == ActorKind.AGENT ? 1 : 0;
                } else if (!delivery.deliveredAt().isBefore(previousStart)) {
                    lastWeek++;
                }
                if (!delivery.deliveredAt().isBefore(cycleStart) && delivery.cycleHours() != null) {
                    cycles.add(delivery.cycleHours() / 24.0);
                }
            }
            if (project.sprintHours() != null) {
                anySprint = true;
                hours += project.sprintHours();
            }
            waiting.addAll(project.waiting());
        }
        boolean nothingDone = thisWeek == 0 && lastWeek == 0;
        return new HomeFigures(nothingDone ? null : thisWeek, nothingDone ? null : lastWeek, median(cycles),
                thisWeek == 0 ? null : (int) Math.round(100.0 * byAgents / thisWeek),
                anySprint ? Math.round(hours * 10) / 10.0 : null, waiting.size());
    }

    static Glance glance(com.javadaba.contexts.officium.domain.ports.HomeFacts.GlanceCounts counts, int working) {
        return new Glance(counts.sprintPercent(), working, counts.doing(), counts.review());
    }

    static Double median(List<Double> values) {
        if (values.isEmpty()) {
            return null;
        }
        List<Double> sorted = values.stream().sorted().toList();
        int mid = sorted.size() / 2;
        double value = sorted.size() % 2 == 1 ? sorted.get(mid) : (sorted.get(mid - 1) + sorted.get(mid)) / 2;
        return Math.round(value * 10) / 10.0;
    }
}
