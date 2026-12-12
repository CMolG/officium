package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.Priority;
import com.javadaba.contexts.officium.domain.Project;
import com.javadaba.contexts.officium.domain.StartContextCanary;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.ProjectRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.UUID;

/**
 * card://JAVA-1854: where a context-canary alarm lands. One open card per project carries the tag
 * {@value #TAG}: a new alarm while it is open is a comment on it, never a second card, so a flapping
 * client does not flood the board.
 */
@ApplicationScoped
public class CanaryCardDesk {

    static final String TAG = "context-canary";

    private final CardService cardService;
    private final CardCommentService comments;
    private final CardRepository cards;
    private final ProjectRepository projects;

    @Inject
    public CanaryCardDesk(CardService cardService, CardCommentService comments, CardRepository cards,
            ProjectRepository projects) {
        this.cardService = cardService;
        this.comments = comments;
        this.cards = cards;
        this.projects = projects;
    }

    /** Raises the alarm on the project's open canary card, or opens one; returns that card's id. */
    public UUID raise(UUID projectId, String machine, String kind, StartContextCanary.Alarm alarm) {
        UUID owner = projects.findById(projectId).map(Project::ownerAccountId).orElseThrow();
        Actor actor = Actor.agent(owner, "Context canary");
        String text = alarm.cause() + ", seen on " + kind + " sessions on " + machine
                + ". Baseline median " + alarm.baselineTokens() + " tokens, newest three " + alarm.windowTokens()
                + " (jump began " + alarm.jumpStart() + ").";
        List<Card> open = cards.findAllByProject(projectId).stream()
                .filter(card -> card.tags().contains(TAG))
                .filter(card -> card.status() != Status.DONE && card.status() != Status.REJECTED)
                .toList();
        if (!open.isEmpty()) {
            Card card = open.get(0);
            comments.add(owner, projectId, card.key(), text, actor);
            return card.id();
        }
        CardService.NewCard card = new CardService.NewCard(alarm.cause(), text,
                null, Status.REFINE, Priority.HIGH, Executor.AI, Category.REGRESSION, null, null,
                List.of("cost", "context-budget", TAG), List.of(), List.of(), List.of(), null, null);
        return cardService.create(owner, projectId, card, actor).id();
    }
}
