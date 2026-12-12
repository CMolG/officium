package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.SpendStop;
import com.javadaba.contexts.officium.domain.ports.SpendCapRepository;
import com.javadaba.contexts.officium.domain.ports.SpendStopRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The spend caps in {@code metrics.get} (card://JAVA-2157, decision 9): the setting and each stop of the period. Null
 * for a project that never turned the caps on and has no stop, so its metrics do not change. Kept apart from
 * {@link MetricsService}, which is at the file-size bar.
 */
public record MetricsSpendCaps(boolean enabled, String unit, Map<String, Double> defaults, List<Stop> stops,
        int total) {

    /** One stop: the card's key, what it had spent and the cap, and the person's answer once there is one. */
    public record Stop(String card, double spent, double cap, Instant stoppedAt, String answer, Instant answeredAt) {
    }

    static MetricsSpendCaps of(UUID projectId, SpendCapRepository caps, SpendStopRepository stops,
            Map<UUID, Card> cards, Instant from, Instant to) {
        var setting = caps.settings(projectId).map(SpendCapRepository.Stored::settings);
        List<SpendStop> inPeriod = stops.between(projectId, from, to);
        if (setting.map(s -> !s.enabled()).orElse(true) && inPeriod.isEmpty()) {
            return null;
        }
        List<Stop> rows = inPeriod.stream()
                .map(s -> new Stop(keyOf(cards, s.cardId()), s.spent(), s.cap(), s.stoppedAt(),
                        s.answer() == null ? null : s.answer().wire(), s.answeredAt()))
                .toList();
        return new MetricsSpendCaps(setting.map(s -> s.enabled()).orElse(false),
                setting.map(s -> s.unit().wire()).orElse("usd"), setting.map(s -> s.defaults()).orElse(Map.of()), rows,
                rows.size());
    }

    private static String keyOf(Map<UUID, Card> cards, UUID cardId) {
        Card card = cards.get(cardId);
        return card == null ? cardId.toString() : card.key();
    }
}
