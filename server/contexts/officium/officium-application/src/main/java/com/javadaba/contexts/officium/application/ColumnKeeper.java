package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.AgentRun;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.CardRules;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.AgentRunRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.ProjectRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * card://JAVA-2221: the server keeps the board's columns true to what they say. In progress is a card an agent works
 * now, so an agent card nobody has touched for {@link #LAPSE} (no live session, no sign of life), or that an open
 * blocker holds back, goes back to To do ({@link #returnLapsed}); a wall parks its card at once, in the MCP gate. A
 * crash or a forgotten move never leaves a card that looks worked and is not. Moves are
 * made as an agent on the project owner's account, as the spike time box does, and each says why in a comment.
 */
@ApplicationScoped
public class ColumnKeeper {

    static final String AGENT_NAME = "Officium column keeper";

    /** Quiet time after which an unheld In progress card returns to To do: longer than a crashed slot's resume. */
    static final Duration LAPSE = Duration.ofMinutes(60);

    private static final Logger LOG = Logger.getLogger(ColumnKeeper.class.getName());

    private final CardService cards;
    private final CardCommentService comments;
    private final CardRepository cardStore;
    private final ProjectRepository projects;
    private final AgentRunRepository runs;
    private final Clock clock;

    public ColumnKeeper(CardService cards, CardCommentService comments, CardRepository cardStore,
            ProjectRepository projects, AgentRunRepository runs, Clock clock) {
        this.cards = cards;
        this.comments = comments;
        this.cardStore = cardStore;
        this.projects = projects;
        this.runs = runs;
        this.clock = clock;
    }

    /**
     * @return how many cards went back to To do; one that fails is logged and the rest still go. A card an open
     *     blocker holds back goes at once; any other waits out {@link #LAPSE}. A card with a live session is never
     *     touched: its agent works it.
     */
    public int returnLapsed() {
        Instant now = Instant.now(clock);
        int returned = 0;
        for (Card card : inProgressAgentCards()) {
            if (!lapsed(card, now)) {
                continue;
            }
            try {
                returnToTodo(card);
                returned++;
            } catch (RuntimeException failed) {
                LOG.log(Level.WARNING, "Card " + card.key() + " not returned to To do by the column keeper", failed);
            }
        }
        return returned;
    }

    private void returnToTodo(Card card) {
        UUID owner = projects.findById(card.projectId()).orElseThrow().ownerAccountId();
        Actor actor = Actor.agent(owner, AGENT_NAME);
        boolean blocked = CardRules.isBlocked(cardStore.blockerStatuses(card.id()));
        cards.move(owner, card.projectId(), card.id(), card.version(), Status.TODO, Integer.MAX_VALUE, actor);
        comments.add(owner, card.projectId(), card.key(), blocked
                ? "Back to To do: an open blocker holds this card back, and In progress is for a card an agent works."
                : "Back to To do: no agent has worked this card for " + LAPSE.toMinutes() + " minutes, and "
                        + "In progress is for a card an agent works now. Starting work on it moves it back.",
                actor);
    }

    private boolean lapsed(Card card, Instant now) {
        if (held(card)) {
            return false;
        }
        if (CardRules.isBlocked(cardStore.blockerStatuses(card.id()))) {
            return true;
        }
        Instant lastSign = runs.latestOf(List.of(card.id())).stream().map(AgentRun::lastSeenAt)
                .filter(seen -> seen != null && seen.isAfter(card.updatedAt())).findFirst().orElse(card.updatedAt());
        return now.isAfter(lastSign.plus(LAPSE));
    }

    /**
     * A session holds the card itself, or holds its epic: a sweep's run is on the epic, and its checkpoints in
     * In progress are the sweep's work (they may wait on a sibling in Review, or build for over an hour).
     */
    private boolean held(Card card) {
        if (runs.findOpen(card.id()).isPresent()) {
            return true;
        }
        return card.epic() != null && cardStore.findByKey(card.projectId(), card.epic())
                .filter(epic -> runs.findOpen(epic.id()).isPresent()).isPresent();
    }

    private List<Card> inProgressAgentCards() {
        List<Card> found = new ArrayList<>();
        for (Category category : Category.values()) {
            if (category != Category.EPIC && category != Category.SPIKE) {
                cardStore.findLive(category, Status.DOING).stream()
                        .filter(card -> card.executor() == Executor.AI).forEach(found::add);
            }
        }
        return found;
    }
}
