package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardWorkflow;
import com.javadaba.contexts.officium.domain.GoverningWorkflow;
import com.javadaba.contexts.officium.domain.MatrixWorkflow;
import com.javadaba.contexts.officium.domain.RoleMatrix;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.CardWorkflowWriter;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Writes the workflow of a card that enters Refine with none, from the matrix and with no session (card://JAVA-2187),
 * when the project's {@code workflowAuthor} is {@code server}. The drafted workflow answers what the matrix answers, so
 * nothing is lost by skipping the workflow session: only its launch. A card in a live epic gets the part for its row
 * on the epic's workflow (the epic's own, drafted if it has none), since that one governs it (JAVA-1885).
 */
@ApplicationScoped
public class ServerWorkflowAuthor {

    static final Actor SERVER = Actor.agent(new UUID(0, 0), "Officium server");

    private final ExecutionModeSettings modes;
    private final CardRepository cards;
    private final CardWorkflowWriter writer;
    private final RoleMatrixService roleMatrices;
    private final RoleCatalog catalog;
    private final ActivityPublisher activity;

    @Inject
    public ServerWorkflowAuthor(ExecutionModeSettings modes, CardRepository cards, CardWorkflowWriter writer,
            RoleMatrixService roleMatrices, RoleCatalog catalog, ActivityPublisher activity) {
        this.modes = modes;
        this.cards = cards;
        this.writer = writer;
        this.roleMatrices = roleMatrices;
        this.catalog = catalog;
        this.activity = activity;
    }

    /**
     * True when the card is governed by a workflow after this call, written now or already there; false when the
     * project's author is a session, or the server cannot draft one (no category). Idempotent.
     */
    public boolean ensure(UUID projectId, String key) {
        if (!modes.effective(projectId).serverWritesWorkflows()) {
            return false;
        }
        Optional<Card> found = cards.findByKey(projectId, key).filter(card -> !card.deleted());
        if (found.isEmpty() || found.get().category() == null) {
            return false;
        }
        Card card = found.get();
        GoverningWorkflow governing = GoverningWorkflow.of(card, cards);
        if (governing.workflow() != null) {
            return true;
        }
        RoleMatrix matrix = roleMatrices.effective(projectId);
        if (governing.epic() == null) {
            return MatrixWorkflow.draft(matrix, catalog.rules(), card.category(), card.subtype(), card.signals())
                    .map(workflow -> write(card, workflow)).orElse(false);
        }
        Card epic = cards.findByKey(projectId, governing.epic()).orElseThrow();
        String row = MatrixWorkflow.rowOf(card.category(), card.subtype());
        CardWorkflow next = epic.workflow() == null
                ? MatrixWorkflow.draftEpic(matrix, catalog.rules(), row)
                : MatrixWorkflow.extend(epic.workflow(), matrix, catalog.rules(), row);
        return write(epic, next);
    }

    private boolean write(Card target, CardWorkflow workflow) {
        Instant now = Instant.now();
        Card updated = target.withWorkflow(workflow).editedBy(SERVER, now);
        if (!writer.updateIfVersion(updated, target.version())) {
            return false;
        }
        activity.record(target.projectId(), updated.id(), updated.key(), SERVER, "card.workflow",
                "Workflow written from the matrix", now);
        activity.publish("card.updated", target.projectId(), updated.id(), updated.key(), updated.version(), SERVER,
                now);
        return true;
    }
}
