package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.PathHold;
import com.javadaba.contexts.officium.domain.ports.ProtectedPathsRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The protected paths in {@code metrics.get} (card://JAVA-2159): the setting and each hold of the period. Null for a
 * project that never turned the list on and has no hold, so its metrics do not change. Kept apart from
 * {@link MetricsService}, which is at the file-size bar.
 */
public record MetricsProtectedPaths(boolean enabled, int entries, List<Hold> holds, int total) {

    /** One hold: the card's key, the paths held, who read them, and the person's answer once there is one. */
    public record Hold(String card, List<String> paths, String source, Instant heldAt, String answer,
            Instant answeredAt) {
    }

    static MetricsProtectedPaths of(UUID projectId, ProtectedPathsRepository repository, Map<UUID, Card> cards,
            Instant from, Instant to) {
        var stored = repository.settings(projectId).map(ProtectedPathsRepository.Stored::paths);
        List<PathHold> inPeriod = repository.between(projectId, from, to);
        if (stored.map(p -> !p.enabled()).orElse(true) && inPeriod.isEmpty()) {
            return null;
        }
        List<Hold> rows = inPeriod.stream()
                .map(h -> new Hold(keyOf(cards, h.cardId()), h.hits().stream().map(hit -> hit.path()).toList(),
                        h.source().wire(), h.heldAt(), h.answer() == null ? null : h.answer().wire(), h.answeredAt()))
                .toList();
        return new MetricsProtectedPaths(stored.map(p -> p.enabled()).orElse(false),
                stored.map(p -> p.entries().size()).orElse(0), rows, rows.size());
    }

    private static String keyOf(Map<UUID, Card> cards, UUID cardId) {
        Card card = cards.get(cardId);
        return card == null ? cardId.toString() : card.key();
    }
}
