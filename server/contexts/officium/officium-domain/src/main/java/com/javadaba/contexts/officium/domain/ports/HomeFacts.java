package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Batched facts for the projects home. Each read is scoped to the supplied visible projects. */
public interface HomeFacts {
    /** Complete move histories of live cards with a move at or after the cutoff, ordered chronologically. */
    List<DeliveryFlow.Move> movesOfCardsMovedSince(Collection<UUID> projectIds, Instant cutoff);
    /** Hours from each started active sprint's UTC start date through today. Missing means no started sprint. */
    Map<UUID, Double> activeSprintHours(Collection<UUID> projectIds, LocalDate today);
    /** Human-executor cards needing a person, union open requests readable by this account. */
    Set<UUID> waitingCardIds(Collection<UUID> projectIds, UUID accountId);
    Map<UUID, GlanceCounts> glanceCounts(Collection<UUID> projectIds);

    /** Live creation/movement candidates with their complete history, plus period-scoped unresolved work. */
    AwayFacts awayFacts(Collection<UUID> projectIds, UUID accountId, Instant since, Instant until);

    record AwayCard(UUID id, Status status, Instant createdAt, Actor createdBy) {
    }
    record AwayFacts(List<AwayCard> cards, List<ActivityEntry> history, Set<UUID> waiting) {
    }

    record GlanceCounts(int doing, int review, int sprintCards, int sprintFinished) {
        public Integer sprintPercent() {
            return sprintCards == 0 ? null : (int) Math.round(100.0 * sprintFinished / sprintCards);
        }
    }
}
