package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.AgentWorkService;
import com.javadaba.contexts.officium.application.CardFormService;
import com.javadaba.contexts.officium.application.CardDetailService;
import com.javadaba.contexts.officium.application.CardRequestService;
import com.javadaba.contexts.officium.application.CardService;
import com.javadaba.contexts.officium.application.NeedsHumanItems;
import com.javadaba.contexts.officium.application.WakeReasonSettings;
import com.javadaba.contexts.officium.application.CardView;
import com.javadaba.contexts.officium.application.ColumnParking;
import com.javadaba.contexts.officium.application.ReviewCreationGuard;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.HumanCardContract;
import com.javadaba.platform.mcp.McpParams;

import java.util.List;
import java.util.UUID;

/**
 * What {@code cards.requestHuman} checks before a wall is created: a review creates no cards (the review
 * guard), and an agent's wall is born with a form or says why it has none (JAVA-1783). Its own class so the
 * operation registry stays under its size bar.
 */
final class McpWallGate {

    private McpWallGate() {
    }

    /** cards.requestHuman: the checks, then the wall; a named wake reason is written into its {@code why}. */
    static Object requestHuman(CardService cards, CardFormService cardForms, CardDetailService details,
            AgentWorkService agentWork, WakeReasonSettings wakes, OfficiumCaller caller, JsonNode params) {
        UUID projectId = McpParams.uuid(params, "projectId");
        ReviewCreationGuard.requireNotReviewing(agentWork, caller.accountId(), projectId,
                McpParams.string(params, "workingOn", null));
        String title = McpParams.requiredString(params, "title");
        String why = McpParams.requiredString(params, "why");
        String steps = McpParams.requiredString(params, "steps");
        HumanCardContract.requireForm(caller.actor().kind(), Executor.HUMAN, params.hasNonNull("form"),
                why + "\n" + steps);
        String line = McpWakeGate.line(wakes, caller, projectId, Executor.HUMAN,
                McpParams.string(params, "reason", null), why + "\n" + steps);
        CardService.RequestHuman wall = new CardService.RequestHuman(title,
                McpWakeGate.append(why, line), steps, McpParams.requiredString(params, "doneWhen"),
                McpParams.stringArray(params, "unblocks"),
                params.hasNonNull("assignee") ? OfficiumMcpRegistry.toAssignee(params.get("assignee")) : null,
                OfficiumMcpRegistry.category(params));
        if (!params.hasNonNull("form")) {
            CardView created = cards.requestHuman(caller.accountId(), projectId, wall, caller.actor());
            parkBlocked(cards, agentWork, caller, projectId, wall.unblocks());
            return created;
        }
        CardView created = cardForms.requestHuman(caller.accountId(), projectId, wall,
                McpCardForms.toFormSpec(params.get("form")), caller.actor());
        parkBlocked(cards, agentWork, caller, projectId, wall.unblocks());
        return details.get(caller.accountId(), projectId, created.key());
    }

    private static void parkBlocked(CardService cards, AgentWorkService agentWork, OfficiumCaller caller,
            UUID projectId, List<String> keys) {
        ColumnParking.parkBlocked(cards, agentWork, caller.accountId(), projectId, keys, caller.actor());
    }

    /** cards.setExecutor: an existing card an agent turns human answers to the same contract as a new wall. */
    static CardView setExecutor(CardService cards, CardFormService cardForms, WakeReasonSettings wakes,
            OfficiumCaller caller, JsonNode params) {
        UUID projectId = McpParams.uuid(params, "projectId");
        UUID cardId = McpCardRef.id(cards, caller, params);
        Executor executor = Executor.fromWire(McpParams.requiredString(params, "executor"));
        int version = McpParams.integer(params, "expectedVersion", 0);
        if (executor == Executor.HUMAN && caller.actor().kind() == ActorKind.AGENT) {
            String keyOrId = cardId.toString();
            CardView card = cards.get(caller.accountId(), projectId, keyOrId);
            HumanCardContract.requireForm(caller.actor().kind(), executor,
                    cardForms.find(caller.accountId(), projectId, keyOrId).isPresent(), card.description());
            String line = McpWakeGate.line(wakes, caller, projectId, executor,
                    McpParams.string(params, "reason", null), card.description());
            if (line != null) {
                version = cards.update(caller.accountId(), projectId, cardId, version,
                        new CardService.CardEdit(null, McpWakeGate.append(card.description(), line), null, null,
                                null, null, null, null, null, null),
                        caller.actor()).version();
            }
        }
        return cards.setExecutor(caller.accountId(), projectId, cardId, version, executor,
                params.hasNonNull("assignee") ? OfficiumMcpRegistry.toAssignee(params.get("assignee")) : null,
                caller.actor());
    }

    /** cards.needsHuman: human cards (with `hasForm`) and the AI cards an agent waits on with an open request. */
    static List<NeedsHumanItems.NeedsHumanItem> needsHuman(CardService cards, CardFormService cardForms,
            CardRequestService requests, OfficiumCaller caller, JsonNode params) {
        return NeedsHumanItems.list(cards, cardForms, requests, caller.accountId(),
                McpParams.uuid(params, "projectId"), McpParams.string(params, "assignee", null));
    }
}
