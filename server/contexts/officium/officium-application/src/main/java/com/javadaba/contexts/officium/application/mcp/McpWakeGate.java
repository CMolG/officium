package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.CardService;
import com.javadaba.contexts.officium.application.WakeReasonSettings;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.HumanCardContract;
import com.javadaba.contexts.officium.domain.WakeReasons;

import java.util.UUID;

/**
 * Where an agent's human card names why it wakes a person (JAVA-1831): the project's list is read only for an
 * agent making a human card, and the reason it names is written into the card as a {@code Wakes a person:} line.
 */
final class McpWakeGate {

    private McpWakeGate() {
    }

    /** @return the reason line to add to the description, or {@code null}; refuses a human card naming none. */
    static String line(WakeReasonSettings wakes, OfficiumCaller caller, UUID projectId, Executor executor,
            String reasonArg, String description) {
        if (caller.actor().kind() != ActorKind.AGENT || executor != Executor.HUMAN) {
            return null;
        }
        String name = HumanCardContract.requireReason(caller.actor().kind(), executor, wakes.list(projectId),
                reasonArg, description);
        return name == null ? null : WakeReasons.LINE_LABEL + ": " + name;
    }

    static String append(String text, String line) {
        return line == null ? text : (text == null || text.isBlank() ? line : text + "\n\n" + line);
    }

    static CardService.NewCard amend(CardService.NewCard card, String line) {
        return line == null
                ? card
                : new CardService.NewCard(card.title(), append(card.description(), line),
                        card.actionPlan(), card.status(), card.priority(), card.executor(), card.category(),
                        card.estimate(),
                        card.epic(), card.tags(), card.assignees(), card.related(), card.blocks(), card.clientKey(),
                        card.sprintId(), card.signals(), card.subtype());
    }
}
