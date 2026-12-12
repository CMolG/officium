package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.javadaba.contexts.officium.application.AgentWorkService.ProjectWorkView;
import com.javadaba.contexts.officium.application.AgentWorkService.ResumableView;
import com.javadaba.contexts.officium.application.AgentWorkService.WorkingCardView;
import com.javadaba.contexts.officium.application.CardRequestService.OpenRequestRef;
import com.javadaba.contexts.officium.application.CardView;
import com.javadaba.contexts.officium.application.NextRunService.NextRun;
import com.javadaba.contexts.officium.application.NeedsHumanItems.NeedsHumanItem;
import com.javadaba.contexts.officium.domain.CardVisibility;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.Page;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.Provider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The list reads over MCP answer a short card by default (JAVA-1847): the fields a list needs, not the
 * description, plan, review history or workflow, which {@code cards.get} reads once. {@code view: "full"}
 * skips this class. The write answers are shaped by {@link McpCardAnswers}.
 */
final class McpCardListAnswers {

    /** The list reads that answer cards. */
    static final Set<String> KEYS = Set.of("cards.search", "cards.needsHuman", "cards.resumable",
            "cards.workingEverywhere");

    static final List<String> LIST_CARD = List.of("id", "projectId", "key", "title", "status", "priority",
            "executor", "category", "epic", "tags", "signals", "phase", "blocked", "blockedBy", "humanEditPending",
            "version", "updatedAt", "excerpt");

    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private McpCardListAnswers() {
    }

    /** A search has already applied its filters and redactions and loaded its page's review records in bulk. */
    static ObjectNode progress(Page<?> page) {
        var result = MAPPER.createObjectNode().put("view", "progress").put("nextCursor", page.nextCursor());
        var rows = result.putArray("items");
        for (Object card : page.items()) {
            rows.add(progressCard((CardView) card));
        }
        return result;
    }

    static ObjectNode handoff(Page<CardView> page, Map<UUID, List<OpenRequestRef>> requests, Set<UUID> holds,
            boolean projectNeedsPick) {
        var result = MAPPER.createObjectNode().put("view", "handoff").put("nextCursor", page.nextCursor());
        var rows = result.putArray("items");
        for (CardView card : page.items()) {
            var row = progressCard(card).put("phase", card.phase()).put("executor", card.executor())
                    .put("humanEditPending", card.humanEditPending());
            row.set("blockedBy", MAPPER.valueToTree(card.blockedBy()));
            row.set("eligibleRoles", MAPPER.valueToTree(card.eligibleRoles()));
            row.set("mods", MAPPER.valueToTree(card.mods()));
            var configs = row.putObject("runConfigs");
            card.runConfigs().forEach((role, run) -> configs.set(role, compactRun(run)));
            boolean redacted = CardVisibility.Level.REDACTED.wire().equals(card.visibility().level());
            row.put("visibility", card.visibility().level());
            if (redacted) {
                row.putNull("workflowFrom").putNull("workflowReady").putNull("capabilityBlocked")
                        .putNull("openRequests").putNull("runConfig").putNull("runConfigAuthority");
            } else {
                row.put("workflowFrom", card.workflowFrom())
                        .put("workflowReady", card.workflow() != null && card.workflowProblems().isEmpty())
                        .put("capabilityBlocked", holds.contains(card.id()));
                row.set("openRequests", MAPPER.valueToTree(requests.getOrDefault(card.id(), List.of())));
                row.set("runConfig", runConfig(card));
                boolean needsPick = projectNeedsPick || Category.EPIC.wire().equals(card.category())
                        || Phase.REFINE.wire().equals(card.phase()) && card.workflow() == null;
                row.put("runConfigAuthority", needsPick ? "next-run" : "card");
            }
            rows.add(row);
        }
        return result;
    }

    private static JsonNode runConfig(CardView card) {
        if (card.runConfig() == null) {
            return MAPPER.nullNode();
        }
        NextRun run = NextRun.of(card);
        return MAPPER.createObjectNode().put("role", run.role()).put("model", run.model())
                .put("provider", run.provider()).put("effort", run.effort()).put("toolTier", run.toolTier());
    }

    private static ObjectNode compactRun(Map<String, Object> run) {
        var config = MAPPER.createObjectNode();
        for (String field : List.of("model", "effort", "toolTier", "provider")) {
            config.set(field, MAPPER.valueToTree(run.get(field)));
        }
        if (config.path("provider").isNull() && !config.path("model").isNull()) {
            config.put("provider", Provider.CLAUDE_CODE);
        }
        return config;
    }

    private static ObjectNode progressCard(CardView card) {
        var row = MAPPER.createObjectNode().put("key", card.key()).put("status", card.status())
                .put("runState", card.runState()).put("blocked", card.blocked()).put("version", card.version());
        evidence(row, "reviewOutcomes", card.reviewOutcomes(), "id", "at", "verdict", "reviewReturnId");
        evidence(row, "reviewReturns", card.reviewReturns(), "id", "at", "severity", "commentId");
        return row;
    }

    private static void evidence(ObjectNode row, String field, List<?> records, String... fields) {
        if (records == null) {
            row.putNull(field);
            return;
        }
        var values = row.putArray(field);
        for (Object record : records) {
            ObjectNode entry = MAPPER.valueToTree(record);
            values.add(entry.retain(fields));
        }
    }

    static Object shape(Object answer) {
        return switch (answer) {
            case null -> null;
            case Page<?> page -> {
                Map<String, Object> shaped = new LinkedHashMap<>();
                shaped.put("items", page.items().stream().map(McpCardListAnswers::shape).toList());
                shaped.put("nextCursor", page.nextCursor());
                yield shaped;
            }
            case CardView card -> listCard(card);
            case NeedsHumanItem item -> needsHuman(item);
            case ResumableView view -> {
                Map<String, Object> shaped = new LinkedHashMap<>();
                shaped.put("card", listCard(view.card()));
                shaped.put("lastRun", view.lastRun());
                yield shaped;
            }
            case ProjectWorkView view -> {
                Map<String, Object> shaped = new LinkedHashMap<>();
                shaped.put("project", view.project());
                shaped.put("items", view.items().stream().map(McpCardListAnswers::workingCard).toList());
                yield shaped;
            }
            case List<?> items -> items.stream().map(McpCardListAnswers::shape).toList();
            default -> answer;
        };
    }

    /** JAVA-1133: a short card plus its wall form flag and the open request an agent waits on (or null). */
    private static ObjectNode needsHuman(NeedsHumanItem item) {
        ObjectNode out = listCard(item.card());
        out.put("hasForm", item.hasForm());
        out.set("request", MAPPER.valueToTree(item.request()));
        return out;
    }

    private static Map<String, Object> workingCard(WorkingCardView item) {
        Map<String, Object> shaped = new LinkedHashMap<>();
        shaped.put("work", item.work());
        shaped.put("card", listCard(item.card()));
        return shaped;
    }

    private static ObjectNode listCard(CardView card) {
        JsonNode node = MAPPER.valueToTree(card);
        ObjectNode out = MAPPER.createObjectNode();
        for (String field : LIST_CARD) {
            if (node.has(field)) {
                out.set(field, node.get(field));
            }
        }
        return out;
    }
}
