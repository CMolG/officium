package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cards still in Done by last entry into that column. Costs and known defects follow that cohort across periods.
 * Goal tags express intent only. A card may serve both goals, so their counts must not be added together.
 */
public record ProductProgress(int features, int improvements, int fixes, int other, int withRegressions, int defects,
        int covered, Long grossTokens, Long freshAndOutput, int revenue, int visibility, int unassigned) {

    public static ProductProgress of(Map<UUID, Card> cards, Map<UUID, Instant> arrivals, Map<UUID, TokenUsage> tokens,
            List<EscapedDefect> defects, Instant start, Instant end) {
        Set<UUID> product = new HashSet<>();
        int features = 0, improvements = 0, fixes = 0, other = 0;
        int revenue = 0, visibility = 0, unassigned = 0, covered = 0;
        long freshAndOutput = 0, cached = 0;
        for (Card card : cards.values()) {
            Instant at = arrivals.get(card.id());
            if (card.status() != Status.DONE || card.deleted() || at == null || at.isBefore(start)
                    || !at.isBefore(end)) {
                continue;
            }
            if (LineageContract.corrective(card.category()) && QualityLineage.parse(card.description()).isPresent()) {
                fixes++;
                continue;
            }
            switch (card.category()) {
                case EPIC -> {
                    continue;
                }
                case FEATURE, USER_STORY -> features++;
                case ENHANCEMENT -> improvements++;
                case BUG, HOTFIX, REGRESSION -> {
                    fixes++;
                    continue;
                }
                case null, default -> {
                    other++;
                    continue;
                }
            }
            product.add(card.id());
            boolean earns = card.tags().contains("goal-revenue");
            boolean reaches = card.tags().contains("goal-visibility");
            if (earns)
                revenue++;
            if (reaches)
                visibility++;
            if (!earns && !reaches)
                unassigned++;
            TokenUsage recorded = tokens.get(card.id());
            if (recorded != null) {
                covered++;
                freshAndOutput = Math.addExact(freshAndOutput,
                        Math.addExact(recorded.tokensIn(), recorded.tokensOut()));
                cached = Math.addExact(cached, recorded.cachedTokensIn());
            }
        }
        var escapes = defects.stream().filter(d -> product.contains(d.originCardId())).toList();
        int affected = (int) escapes.stream().map(EscapedDefect::originCardId).distinct().count();
        return new ProductProgress(features, improvements, fixes, other, affected, escapes.size(), covered,
                covered == 0 ? null : Math.addExact(freshAndOutput, cached), covered == 0 ? null : freshAndOutput,
                revenue, visibility, unassigned);
    }
}
