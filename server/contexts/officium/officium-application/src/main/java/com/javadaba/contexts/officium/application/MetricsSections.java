package com.javadaba.contexts.officium.application;

import static com.javadaba.contexts.officium.application.MetricsService.round;

import com.javadaba.contexts.officium.application.MetricsService.MetricsView;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardTimeEntry;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.DeliveryFlow;
import com.javadaba.contexts.officium.domain.RejectionTally;
import com.javadaba.contexts.officium.domain.ReviewReturnTally;
import com.javadaba.contexts.officium.domain.TimeConcept;
import com.javadaba.contexts.officium.domain.TimeSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** The plain sections of {@link MetricsView}, out of {@link MetricsService} to keep it under the file bar. */
final class MetricsSections {

    static final int LONGEST_OPEN = 10;

    private MetricsSections() {
    }

    /** The cards the period rejected, by reason and category (card://JAVA-1415). */
    static MetricsView.Rejected rejected(RejectionTally tally) {
        return new MetricsView.Rejected(tally.total(),
                tally.byReason().stream().map(r -> new MetricsView.ReasonCount(r.reason().wire(), r.count())).toList(),
                tally.byCategory().stream().map(c -> new MetricsView.CategoryCount(
                        c.category() == null ? null : c.category().wire(), c.count())).toList());
    }

    /** The send-backs of the period, by reason and category, and the first-time pass share (card://JAVA-1416). */
    static MetricsView.ReviewReturns reviewReturns(ReviewReturnTally tally) {
        return new MetricsView.ReviewReturns(tally.total(),
                tally.byReason().stream().map(r -> new MetricsView.ReasonCount(r.reason().wire(), r.count())).toList(),
                tally.byCategory().stream().map(c -> new MetricsView.CategoryCount(
                        c.category() == null ? null : c.category().wire(), c.count())).toList(),
                new MetricsView.FirstTimePass(tally.firstTimePass().passed(), tally.firstTimePass().firstTime(),
                        tally.firstTimePass().share()));
    }

    /** Imputed is every agent's, from runs and from sessions; refine, test and work split the same total
     *  by what it was spent on (JAVA-245, JAVA-983). */
    static MetricsView.Hours hours(List<CardTimeEntry> time) {
        double manual = time.stream().filter(e -> e.source() == TimeSource.MANUAL).mapToDouble(CardTimeEntry::hours)
                .sum();
        double total = time.stream().mapToDouble(CardTimeEntry::hours).sum();
        double refine = time.stream().filter(e -> e.concept() == TimeConcept.REFINE)
                .mapToDouble(CardTimeEntry::hours).sum();
        double test = time.stream().filter(e -> e.concept() == TimeConcept.TEST)
                .mapToDouble(CardTimeEntry::hours).sum();
        return new MetricsView.Hours(round(total), round(total - manual), round(manual), round(refine), round(test),
                round(total - refine - test));
    }

    /** Per category of the cards delivered. The mean of logged hours counts only cards with any: a
     *  card nobody logged time on says nothing about how long its kind takes. */
    static List<MetricsView.CategoryStat> byCategory(List<DeliveryFlow.Delivery> delivered, Map<UUID, Card> byId,
            Map<UUID, Double> loggedByCard) {
        Map<Optional<Category>, List<DeliveryFlow.Delivery>> groups = new LinkedHashMap<>();
        for (DeliveryFlow.Delivery delivery : delivered) {
            groups.computeIfAbsent(Optional.ofNullable(byId.get(delivery.cardId()).category()),
                    k -> new ArrayList<>()).add(delivery);
        }
        List<MetricsView.CategoryStat> result = new ArrayList<>();
        for (Map.Entry<Optional<Category>, List<DeliveryFlow.Delivery>> group : groups.entrySet()) {
            List<DeliveryFlow.Delivery> items = group.getValue();
            Double meanCycle = mean(items.stream().map(DeliveryFlow.Delivery::cycleHours).filter(Objects::nonNull)
                    .toList());
            Double meanLogged = mean(items.stream().map(d -> loggedByCard.get(d.cardId()))
                    .filter(h -> h != null && h > 0).toList());
            result.add(new MetricsView.CategoryStat(group.getKey().map(Category::wire).orElse(null), items.size(),
                    meanCycle, meanLogged));
        }
        result.sort(Comparator.comparingInt(MetricsView.CategoryStat::delivered).reversed());
        return result;
    }

    static List<MetricsView.OpenCard> longestOpen(Collection<Card> all, Map<UUID, Instant> lastArrivals,
            Instant now) {
        return all.stream()
                .filter(c -> !c.status().finished() && !c.status().closed())
                .sorted(Comparator.comparing(Card::createdAt))
                .limit(LONGEST_OPEN)
                .map(c -> new MetricsView.OpenCard(c.key(), c.title(), c.status().wire(),
                        c.category() == null ? null : c.category().wire(),
                        round(DeliveryFlow.hoursBetween(c.createdAt(), now)),
                        round(DeliveryFlow.hoursBetween(lastArrivals.getOrDefault(c.id(), c.createdAt()), now))))
                .toList();
    }

    private static Double mean(List<Double> values) {
        return values.isEmpty() ? null : round(values.stream().mapToDouble(Double::doubleValue).average().orElse(0));
    }
}
