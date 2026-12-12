package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.Status;

import java.util.List;
import java.util.UUID;

/**
 * card://JAVA-2221: the cards a wall holds back are not worked while it stands, so an agent's card in In progress
 * moves to To do with the wall and its own session ends. A card already elsewhere is left alone, which is what makes
 * a retried call safe; an epic is never parked (it is worked through its checkpoints), and a checkpoint's stop
 * signal is its own: a sweep's run is held on the epic and goes on.
 */
public final class ColumnParking {

    private ColumnParking() {
    }

    /** Parks each blocked, In progress, agent-executed, non-epic card among {@code keys}. */
    public static void parkBlocked(CardService cards, AgentWorkService agentWork, UUID accountId, UUID projectId,
            List<String> keys, Actor actor) {
        for (String key : keys == null ? List.<String>of() : keys) {
            CardView card = cards.get(accountId, projectId, key);
            if (card.blocked() && Status.DOING.wire().equals(card.status())
                    && Executor.AI.wire().equals(card.executor()) && !Category.EPIC.wire().equals(card.category())) {
                // card://JAVA-2652: a completed sibling in Review is satisfied within an action sweep.
                WorkPick unit = card.epic() == null ? WorkPick.alone(card) : agentWork.unit(accountId, projectId, key);
                if (unit.sweep() != null && "action".equals(unit.sweep().phase())
                        && unit.sweep().checkpoints().stream().anyMatch(c -> c.id().equals(card.id()) && c.ready())) {
                    continue;
                }
                CardView parked = cards.move(accountId, projectId, card.id(), card.version(), Status.TODO,
                        Integer.MAX_VALUE, actor);
                agentWork.follow(projectId, parked, actor, AgentWorkService.Signal.STOPS);
            }
        }
    }
}
