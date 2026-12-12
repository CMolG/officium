package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.CardDetailView;
import com.javadaba.contexts.officium.application.CardView;
import com.javadaba.contexts.officium.domain.CardComment;
import com.javadaba.contexts.officium.domain.RemediationPlan;
import com.javadaba.contexts.officium.domain.ReviewMatrix;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The opt-in focused views of {@code cards.get} (card://JAVA-3113): {@code plan}, {@code review} and {@code changes}.
 * Each is derived from the {@link CardDetailView} the operation already composed for this caller, so authorization,
 * holdout filtering and what a redacted card shows are decided before a view exists, and no view carries holdout
 * checks. Without {@code view}, or with {@code short} or {@code full}, nothing here runs.
 */
final class McpCardViews {

    static final List<String> VIEWS = List.of("plan", "review", "changes");

    private McpCardViews() {
    }

    static Object of(String view, CardDetailView detail, JsonNode params) {
        return switch (view) {
            case "plan" -> plan(detail);
            case "review" -> review(detail);
            default -> McpCardChanges.of(detail, params.hasNonNull("cursor") ? params.get("cursor").asText() : null,
                    header("changes", detail.card()));
        };
    }

    static Map<String, Object> plan(CardDetailView detail) {
        CardView card = detail.card();
        Map<String, Object> out = header("plan", card);
        out.put("title", card.title());
        out.put("actionPlan", card.actionPlan());
        out.put("workflow", card.workflow());
        out.put("workflowFrom", card.workflowFrom());
        out.put("workflowProblems", card.workflowProblems());
        out.put("checkpointProgress", card.checkpointProgress());
        return out;
    }

    /**
     * Every send-back the card has had, found by the link its entry holds to its comment, never by position in the
     * thread: later comments cannot push one out, and the thread read here is the whole one, not the tail the short
     * answer keeps. Comments come back as written (id, author, time, exact text). The send-back's own review exit and
     * its remediation plan ride along; {@code exact} is the full read.
     */
    static Map<String, Object> review(CardDetailView detail) {
        CardView card = detail.card();
        List<CardComment> thread = detail.comments();
        List<CardView.ReviewReturnView> returns = card.reviewReturns() == null ? List.of() : card.reviewReturns();
        List<CardView.ReviewOutcomeView> outcomes = card.reviewOutcomes() == null ? List.of() : card.reviewOutcomes();
        List<Map<String, Object>> sendBacks = new ArrayList<>();
        for (int i = 0; i < returns.size(); i++) {
            CardView.ReviewReturnView entry = returns.get(i);
            Optional<CardComment> comment = thread.stream().filter(c -> c.id().equals(entry.commentId())).findFirst();
            Instant from = i == 0 ? Instant.MIN : returns.get(i - 1).at();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", entry.id());
            row.put("at", entry.at());
            row.put("by", entry.by());
            row.put("role", entry.role());
            row.put("from", entry.from());
            row.put("to", entry.to());
            row.put("reasons", entry.reasons());
            row.put("severity", entry.severity());
            row.put("sendBackComment", comment.map(McpCardViews::exact).orElse(null));
            row.put("review", outcomes.stream().filter(o -> entry.id().equals(o.reviewReturnId())).findFirst()
                    .orElse(null));
            row.put("remediation", comment.map(c -> remediation(thread, c, from)).orElse(null));
            sendBacks.add(row);
        }
        Instant lastReturn = returns.isEmpty() ? Instant.MAX : returns.getLast().at();
        Map<String, Object> out = header("review", card);
        out.put("reviewRework", card.reviewRework());
        out.put("sendBacks", sendBacks);
        out.put("outcomes", outcomes.stream().filter(o -> o.reviewReturnId() == null).toList());
        out.put("laterComments", thread.stream().filter(c -> c.createdAt().isAfter(lastReturn)).count());
        out.put("exact", Map.of("operation", "cards.get", "params",
                Map.of("projectId", card.projectId().toString(), "keyOrId", card.key(), "view", "full")));
        return out;
    }

    /**
     * The same window {@code UnitContextService} hands a remediation session: this send-back's review round. {@code
     * sources} are the window's comments that hold findings or plan rows, by id and exact text, so the plan is
     * traceable to what was written.
     */
    private static Map<String, Object> remediation(List<CardComment> thread, CardComment sendBack, Instant from) {
        List<CardComment> window = thread.stream().filter(c -> !c.id().equals(sendBack.id())
                && c.createdAt().isAfter(from) && !c.createdAt().isAfter(sendBack.createdAt())).toList();
        RemediationPlan.Resolved resolved = RemediationPlan.resolve(window, sendBack);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("findings", resolved.findings());
        out.put("plan", resolved.plan());
        out.put("sources", window.stream().filter(c -> RemediationPlan.has(c.text())
                || ReviewMatrix.hasFindings(c.text())).sorted(Comparator.comparing(CardComment::createdAt))
                .map(McpCardViews::exact).toList());
        return out;
    }

    /** A comment as written: id, author, time and exact text. */
    private static Map<String, Object> exact(CardComment c) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", c.id());
        out.put("author", c.author());
        out.put("createdAt", c.createdAt());
        out.put("updatedAt", c.updatedAt());
        out.put("parentId", c.parentId());
        out.put("text", c.text());
        return out;
    }

    private static Map<String, Object> header(String view, CardView card) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("view", view);
        out.put("key", card.key());
        out.put("status", card.status());
        out.put("version", card.version());
        return out;
    }
}
