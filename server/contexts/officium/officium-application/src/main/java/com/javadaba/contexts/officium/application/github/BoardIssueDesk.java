package com.javadaba.contexts.officium.application.github;

import com.javadaba.contexts.officium.application.CardService;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.LinkType;
import com.javadaba.contexts.officium.domain.RejectionReason;
import com.javadaba.contexts.officium.domain.RejectionRules;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ThirdPartyText;
import com.javadaba.contexts.officium.domain.ports.CardLinkRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.ProjectRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The GitHub intake's desk on the real board (JAVA-2158): cards are written as the project's owner, named GitHub. */
@ApplicationScoped
public class BoardIssueDesk implements IssueCardDesk {

    private static final String AGENT = "GitHub";

    private final CardService cards;
    private final CardRepository repository;
    private final ProjectRepository projects;
    private final CardLinkRepository cardLinks;

    @Inject
    public BoardIssueDesk(CardService cards, CardRepository repository, ProjectRepository projects,
            CardLinkRepository cardLinks) {
        this.cards = cards;
        this.repository = repository;
        this.projects = projects;
        this.cardLinks = cardLinks;
    }

    @Override
    public Opened open(UUID projectId, String title, String description, String clientKey, boolean bug) {
        UUID owner = owner(projectId);
        var view = cards.create(owner, projectId,
                new CardService.NewCard(title, description, null, Status.REFINE, null, Executor.AI,
                        bug ? Category.BUG : Category.ENHANCEMENT, null, null,
                        List.of("github-issue", ThirdPartyText.TAG), List.of(), List.of(), List.of(), clientKey),
                Actor.agent(owner, AGENT));
        return new Opened(view.id(), view.key());
    }

    @Override
    public Optional<Status> statusOf(UUID projectId, UUID cardId) {
        return repository.findById(projectId, cardId).filter(card -> card.deletedAt() == null).map(Card::status);
    }

    @Override
    public boolean waitingOnPerson(UUID projectId, UUID cardId) {
        return cardLinks.findByCard(cardId).stream()
                .filter(link -> link.type() == LinkType.BLOCKS && link.targetCardId().equals(cardId))
                .map(link -> repository.findById(projectId, link.sourceCardId()))
                .flatMap(Optional::stream)
                .anyMatch(wall -> wall.deletedAt() == null && wall.executor() == Executor.HUMAN
                        && wall.status() != Status.DONE && wall.status() != Status.REJECTED);
    }

    @Override
    public void rejectNotNeeded(UUID projectId, UUID cardId, String note) {
        UUID owner = owner(projectId);
        Card card = repository.findById(projectId, cardId).orElseThrow();
        cards.move(owner, projectId, cardId, card.version(), Status.REJECTED, 0,
                new RejectionRules.Request(RejectionReason.NOT_NEEDED.wire(), note, null), Actor.agent(owner, AGENT));
    }

    private UUID owner(UUID projectId) {
        return projects.findById(projectId).orElseThrow().ownerAccountId();
    }
}
