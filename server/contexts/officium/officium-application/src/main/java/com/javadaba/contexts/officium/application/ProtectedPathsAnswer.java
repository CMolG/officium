package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.PathHold;
import com.javadaba.contexts.officium.domain.ReviewReturns;
import com.javadaba.contexts.officium.domain.Status;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.UUID;

/**
 * The send-back half of a person's answer to a protected paths hold (card://JAVA-2159): the card goes to To do with
 * findings the server writes, naming each path, its glob and its reason, then the person's note. From Review or Deploy
 * it is the ADR 0031 send-back with the reason {@code scope-drift}; from Doing or Ready, a comment and a move.
 */
@ApplicationScoped
public class ProtectedPathsAnswer {

    private final CardService cards;
    private final CardCommentService comments;

    @Inject
    public ProtectedPathsAnswer(CardService cards, CardCommentService comments) {
        this.cards = cards;
        this.comments = comments;
    }

    void sendBack(UUID accountId, UUID projectId, Card card, PathHold hold, String note, Actor actor) {
        String findings = "Protected paths changed, and a person sent the card back:\n\n" + hold.describe()
                + (note == null ? "" : "\n\n" + note);
        if (card.status() == Status.REVIEW || card.status() == Status.DEPLOY) {
            cards.move(accountId, projectId, card.id(), card.version(), Status.TODO, 0, null,
                    new ReviewReturns.Request(List.of("scope-drift"), findings, null), actor);
            return;
        }
        comments.add(accountId, projectId, card.key(), findings, actor);
        cards.move(accountId, projectId, card.id(), cards.get(accountId, projectId, card.key()).version(), Status.TODO,
                0, actor);
    }
}
