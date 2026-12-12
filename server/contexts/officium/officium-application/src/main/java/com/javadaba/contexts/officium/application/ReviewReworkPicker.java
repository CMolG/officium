package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.ReviewRework;
import com.javadaba.contexts.officium.domain.ReviewReturn;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardRepository;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What {@code cards.next} hands out under the review rework cap (card://JAVA-1443): a review card whose streak is at
 * the cap is escalated to refine, so it is passed over and the next eligible card answers. Kept out of
 * {@code CardService} at its size ceiling.
 */
final class ReviewReworkPicker {

    private final CardRepository cards;
    private final CardViewAssembler viewAssembler;
    private final CapabilityRules capabilityRules;

    ReviewReworkPicker(CardRepository cards, CardViewAssembler viewAssembler) {
        this(cards, viewAssembler, null);
    }

    ReviewReworkPicker(CardRepository cards, CardViewAssembler viewAssembler, CapabilityRules capabilityRules) {
        this.capabilityRules = capabilityRules;
        this.cards = cards;
        this.viewAssembler = viewAssembler;
    }

    /**
     * card://JAVA-2668: the first {@code limit} eligible cards in ranking order, none of them stuck at the cap. One
     * ranked read, and one read of the send-backs of its Review cards (none when it holds no Review card; only a Review
     * card can be stuck). Another ranked read only when stuck cards were dropped from a full one.
     */
    List<Card> nextTies(UUID projectId, Set<UUID> skip, boolean beyondSprint, Set<Status> statuses, int limit) {
        Set<UUID> passed = new HashSet<>(skip);
        if (capabilityRules != null) {
            passed.addAll(capabilityRules.heldIds(projectId));
        }
        List<Card> found = new ArrayList<>();
        while (found.size() < limit) {
            int asked = limit - found.size();
            List<Card> read = cards.nextEligible(projectId, passed, beyondSprint, statuses, asked);
            Map<UUID, List<ReviewReturn>> returns = viewAssembler.returnsOf(read.stream()
                    .filter(card -> card.status() == Status.REVIEW).map(Card::id).toList());
            for (Card card : read) {
                passed.add(card.id());
                if (!ReviewRework.stuck(card.status(), returns.getOrDefault(card.id(), List.of()))) {
                    found.add(card);
                }
            }
            if (read.size() < asked) {
                break;
            }
        }
        return found;
    }

    /** The next eligible card in {@code statuses} (empty: all), skipping {@code skip} and every review card past the cap. */
    Optional<Card> next(UUID projectId, Set<UUID> skip, boolean beyondSprint, Set<Status> statuses) {
        return nextTies(projectId, skip, beyondSprint, statuses, 1).stream().findFirst();
    }
}
