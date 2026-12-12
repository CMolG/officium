package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.AgentRun;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.ports.CardRepository;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * JAVA-200: the Doing cards nobody works whose latest run is the account's (split out of {@link AgentWorkService}).
 * card://JAVA-2666: eligibility is read from the stored rows ({@link AiCardRows}); a view is built only for what survives.
 * card://JAVA-2764: the lock is the account, not the machine, so another computer of the same person resumes the card;
 * the asking machine's own cards come first.
 */
final class ResumableCards {

    private ResumableCards() {
    }

    static List<AgentWorkService.ResumableView> of(CardRepository rows, UUID projectId, Set<UUID> working,
            boolean epicMode, AgentRunService runs, UUID accountId, String machine, Function<UUID, CardView> view) {
        Map<UUID, Card> candidates = new LinkedHashMap<>();
        AiCardRows.unworked(rows, projectId, working, epicMode).forEach(card -> candidates.put(card.id(), card));
        Map<UUID, AgentRun> latest = new HashMap<>();
        runs.latestOf(candidates.keySet()).forEach(run -> latest.put(run.cardId(), run));
        return candidates.values().stream()
                .filter(card -> latest.containsKey(card.id())
                        && accountId.equals(latest.get(card.id()).agent().accountId()))
                .sorted(Comparator
                        .comparing(card -> !machine.equalsIgnoreCase(latest.get(card.id()).agent().machine())))
                .map(card -> new AgentWorkService.ResumableView(view.apply(card.id()),
                        AgentWorkService.RunView.of(latest.get(card.id()))))
                .toList();
    }
}
