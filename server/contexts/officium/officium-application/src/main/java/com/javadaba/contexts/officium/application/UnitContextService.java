package com.javadaba.contexts.officium.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.CardComment;
import com.javadaba.contexts.officium.domain.RemediationPlan;
import com.javadaba.contexts.officium.domain.Status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a loop session reads before it starts working (card://JAVA-2604), for the launcher to put in its prompt in
 * cache order: the unit's epic context pack, which is the same bytes for every phase and session of one epic, then
 * the checkpoint (or card) the session builds now, with its plan. A session no longer spends its first turns
 * fetching them, and the part that repeats sits where a prompt cache can reuse it.
 *
 * <p>The pack is the epic description's {@code ## Context Pack} section (its subsections included, the fixed
 * {@code ## Contracts} part among them as {@code ### Contracts}); an epic without one answers none.
 */
@ApplicationScoped
public class UnitContextService {

    private static final Pattern PACK = Pattern.compile("(?ms)^## Context Pack[ \\t]*\\n(.*?)(?=^## |\\z)");

    private final AgentWorkService agentWork;
    private final CardService cards;
    private final RoleMatrixService matrices;
    private final com.javadaba.contexts.officium.domain.ports.CardCommentRepository comments;

    public UnitContextService(AgentWorkService agentWork, CardService cards, RoleMatrixService matrices) {
        this(agentWork, cards, matrices, null);
    }

    @Inject
    public UnitContextService(AgentWorkService agentWork, CardService cards, RoleMatrixService matrices,
            com.javadaba.contexts.officium.domain.ports.CardCommentRepository comments) {
        this.agentWork = agentWork;
        this.cards = cards;
        this.matrices = matrices;
        this.comments = comments;
    }

    /**
     * card://JAVA-2614: a checkpoint back in work after a P0 or P1 send-back is a focused remediation: the session gets
     * the send-back's severity, reasons and findings up front (the launcher adds the rejected change). card://JAVA-2849:
     * {@code plan} resolves the review window's complete rows by finding, using the same policy as the send-back gate.
     */
    public record Remediation(String severity, List<String> reasons, String findings,
            List<RemediationPlan.Row> plan) {
    }

    /**
     * {@code epic}: the epic key, or null; {@code pack}: its context pack, or null; {@code checkpoint}: the work now;
     * {@code excludedMods}: the mods the unit's phase never mounts (card://JAVA-2611), for the session's own mod picker.
     */
    public record UnitContext(String unit, String epic, String pack, Checkpoint checkpoint,
            List<String> excludedMods, List<String> siblings, Remediation remediation) {
    }

    /**
     * The work now. {@code version} and {@code priorFailures} (its review returns so far) are what a supervisor reads
     * before it spawns (card://JAVA-2613); {@code siblings} on the context are the epic's checkpoint keys, whose
     * commits never count as the checkpoint going stale.
     */
    public record Checkpoint(String key, String title, String status, String description, String actionPlan,
            int version, int priorFailures) {
    }

    public UnitContext of(UUID accountId, UUID projectId, String card) {
        WorkPick unit = agentWork.unit(accountId, projectId, card.strip());
        CardView head = unit.card();
        boolean sweep = unit.sweep() != null;
        String epicKey = sweep ? head.key() : blankToNull(head.epic());
        CardView epic = sweep ? head : epicOf(accountId, projectId, epicKey);
        String nowKey = sweep ? unit.sweep().next() : head.key();
        CardView now = nowKey == null ? null : sweep ? cards.get(accountId, projectId, nowKey) : head;
        return new UnitContext(head.key(), epic == null ? null : epic.key(),
                epic == null ? null : packOf(epic.description()),
                now == null
                        ? null
                        : new Checkpoint(now.key(), now.title(), now.status(), now.description(),
                                now.actionPlan(), now.version(),
                                now.reviewReturns() == null ? 0 : now.reviewReturns().size()),
                excludedMods(projectId, card.strip(), sweep, head),
                sweep ? unit.sweep().checkpoints().stream().map(c -> c.key()).toList() : List.of(),
                now == null ? null : remediation(now));
    }

    private static final java.util.Set<String> REWORK = java.util.Set.of(Status.TODO.wire(), Status.DOING.wire());

    /** The last send-back of a card back in work, when it named P0 or P1; null otherwise. */
    private Remediation remediation(CardView now) {
        if (now.reviewReturns() == null || now.reviewReturns().isEmpty() || !REWORK.contains(now.status())) {
            return null;
        }
        CardView.ReviewReturnView last = now.reviewReturns().getLast();
        if (last.severity() == null) {
            return null;
        }
        CardComment sendBack = comments == null || last.commentId() == null
                ? null
                : comments.findById(now.id(), last.commentId()).orElse(null);
        List<CardComment> window = new java.util.ArrayList<>();
        if (sendBack != null) {
            Instant from = now.reviewReturns().size() > 1
                    ? now.reviewReturns().get(now.reviewReturns().size() - 2).at()
                    : Instant.MIN;
            window.addAll(comments.listByCard(now.id()).stream()
                    .filter(c -> !c.id().equals(sendBack.id()) && c.createdAt().isAfter(from)
                            && !c.createdAt().isAfter(sendBack.createdAt()))
                    .toList());
        }
        RemediationPlan.Resolved resolved = RemediationPlan.resolve(window, sendBack);
        return new Remediation(last.severity(), last.reasons(), resolved.findings(), resolved.plan());
    }

    /** A review unit is reviewed, a sweep is built (action), a card is worked in its status's phase. */
    private List<String> excludedMods(UUID projectId, String unit, boolean sweep, CardView head) {
        Phase phase = unit.endsWith("@review")
                ? Phase.REVIEW
                : sweep ? Phase.ACTION : Phase.of(Status.fromWire(head.status())).orElse(null);
        return matrices == null ? List.of() : List.copyOf(matrices.effective(projectId).mods().excluded(phase));
    }

    /** The {@code ## Context Pack} section of an epic description, trimmed; null when there is none. */
    static String packOf(String description) {
        if (description == null) {
            return null;
        }
        Matcher pack = PACK.matcher(description);
        if (!pack.find()) {
            return null;
        }
        String body = pack.group(1).strip();
        return body.isEmpty() ? null : body;
    }

    private CardView epicOf(UUID accountId, UUID projectId, String key) {
        if (key == null || !com.javadaba.contexts.officium.domain.CardKeys.looksLikeKey(key)) {
            return null;
        }
        try {
            return cards.get(accountId, projectId, key);
        } catch (com.javadaba.contexts.officium.domain.OfficiumException missing) {
            return null; // an epic label that names no card has no pack
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
