package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardRoles;
import com.javadaba.contexts.officium.domain.CardWorkflow;
import com.javadaba.contexts.officium.domain.ExecutionPoint;
import com.javadaba.contexts.officium.domain.GoverningWorkflow;
import com.javadaba.contexts.officium.domain.PhaseRun;
import com.javadaba.contexts.officium.domain.RoleMatrix;
import com.javadaba.contexts.officium.domain.RunConfig;
import com.javadaba.contexts.officium.domain.RunShuffle;
import com.javadaba.contexts.officium.domain.ToolTier;
import com.javadaba.contexts.officium.domain.WorkProfile;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.PhaseRunRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps who ran the phase a card leaves (card://JAVA-1527), out of {@code CardService} at its size ceiling: the
 * project's active profile, the role the mover named when it is one of the phase's eligible roles, and that role's
 * cell (the category cell's own when it named none: what the phase is configured with, not a guess at a role).
 * Written once the move committed, like the review outcome.
 *
 * <p>card://JAVA-2193: the row also carries the whole configuration as one {@link ExecutionPoint}, built from the
 * CONFIGURED cell, so a relaunch on another model never moves the point. What the mover's live session says it ran on
 * is stored beside it ({@code executed*}) and a difference is counted by the metrics, never hidden.
 */
final class PhaseRunRecorder {

    private final PhaseRunRepository runs;
    private final RoleMatrixService roleMatrices;
    private final CardRepository cards;
    private final RunContext context;

    PhaseRunRecorder(PhaseRunRepository runs, RoleMatrixService roleMatrices, CardRepository cards,
            RunContext context) {
        this.runs = runs;
        this.roleMatrices = roleMatrices;
        this.cards = cards;
        this.context = context;
    }

    void record(Card before, Card moved, String role, Actor actor, Instant now) {
        if (before.status() == moved.status()) {
            return;
        }
        RoleMatrix matrix = roleMatrices.effective(before.projectId());
        RunShuffle shuffle = roleMatrices.shuffle(before.projectId(), matrix);
        GoverningWorkflow governing = GoverningWorkflow.of(before, cards);
        CardWorkflow workflow = governing.workflow();
        Map<String, RunConfig> cells = CardRoles.runConfigs(matrix, before.category(), before.subtype(),
                before.status(), before.signals(), workflow);
        String ran = role != null && cells.containsKey(role) ? role : null;
        // The shuffle's draw is what the phase ran on (card://JAVA-1858), so Contributions compares the drawn pairs.
        RunConfig cell = shuffle.apply(before.id(), before.category(), before.subtype(), before.status(), ran != null
                ? cells.get(ran)
                : CardRoles.runConfig(matrix, before.category(), before.subtype(), before.status(),
                        before.signals(), workflow).orElse(null));
        String profile = roleMatrices.activeProfile(before.projectId()).map(WorkProfile::id).orElse(null);
        String model = cell == null ? null : cell.model();
        String effort = cell == null || cell.effort() == null ? null : cell.effort().wire();
        List<String> mods = ran == null ? List.of() : modsOf(before, matrix, workflow, ran);
        ToolTier tier = ran == null ? null : context.catalog().toolTiers().get(ran);
        AgentWorkBoard.LiveRun live = context.board().liveRunFor(before.projectId(), before.id()).orElse(null);
        String harness = live == null ? null : live.harness();
        ExecutionPoint point = new ExecutionPoint(before.projectId().toString(), profile,
                before.category() == null ? null : before.category().name(), before.status().name(), ran, model, effort,
                mods, tier == null ? null : tier.wire(), workflowRef(governing), harness, context.release());
        runs.insert(new PhaseRun(UUID.randomUUID(), before.projectId(), before.id(), now, actor.kind(),
                before.status(), moved.status(), before.category(), profile, ran, model, effort, point.id(),
                point.modsColumn(), point.toolTier(), point.workflowRef(), harness, context.release(),
                live == null ? null : live.model(), live == null ? null : live.effort(), null,
                cell == null ? null : cell.provider()));
    }

    private List<String> modsOf(Card card, RoleMatrix matrix, CardWorkflow workflow, String role) {
        return CardRoles.mods(matrix, context.catalog().rules(), card.category(), card.subtype(), card.status(),
                card.signals(), workflow, dropped -> {
                }).getOrDefault(role, List.of());
    }

    /** Which workflow governed the phase: its epic's, the card's own, or none (the matrix answered). */
    private static String workflowRef(GoverningWorkflow governing) {
        String source = governing.inherited() ? governing.epic() : "card";
        return source + ":" + (governing.workflow() == null ? "matrix" : "workflow");
    }
}
