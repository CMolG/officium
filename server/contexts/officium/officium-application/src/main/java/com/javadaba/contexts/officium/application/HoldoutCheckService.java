package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.HoldoutCheck;
import com.javadaba.contexts.officium.domain.HoldoutVisibility;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.Status;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Writes a card's holdout checks (card://JAVA-2156). The set is replaced whole, so a client never reasons about labels:
 * {@code H1}..{@code Hn} are the positions. It touches neither the card's version nor its human-edit flag, because the
 * checks are not the card's text. The reads ride on {@link CardDetailService}, which decides who may see them.
 */
@ApplicationScoped
public class HoldoutCheckService {

    /** One check as a client sends it. */
    public record Draft(String kind, String text) {
    }

    private final CardService cards;
    private final ProjectAccessGuard guard;
    private final QualityLedger quality;
    private final Clock clock;

    @Inject
    public HoldoutCheckService(CardService cards, ProjectAccessGuard guard, QualityLedger quality) {
        this(cards, guard, quality, Clock.systemUTC());
    }

    HoldoutCheckService(CardService cards, ProjectAccessGuard guard, QualityLedger quality, Clock clock) {
        this.cards = cards;
        this.guard = guard;
        this.quality = quality;
        this.clock = clock;
    }

    /** Replaces the card's checks with {@code drafts} and answers what is stored. */
    public List<HoldoutCheckView> replace(UUID accountId, UUID projectId, String keyOrId, List<Draft> drafts,
            Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        if (!quality.holdoutEnabled(projectId)) {
            throw OfficiumException.conflict("holdout_checks_disabled",
                    "This project has holdout checks off: its owner turns them on in the quality settings");
        }
        CardView card = cards.get(accountId, projectId, keyOrId);
        if (!HoldoutVisibility.writable(actor.kind(), Status.fromWire(card.status()))) {
            throw OfficiumException.forbidden("holdout_checks_agent_refine_only",
                    "An agent writes holdout checks only while the card is in refine; a person writes them at any status");
        }
        if (drafts.size() > HoldoutCheck.MAX_CHECKS) {
            throw OfficiumException.badRequest("holdout_checks_too_many",
                    "A card has at most " + HoldoutCheck.MAX_CHECKS + " holdout checks; this has " + drafts.size());
        }
        Instant now = clock.instant();
        List<HoldoutCheck> stored = new ArrayList<>();
        for (int position = 0; position < drafts.size(); position++) {
            Draft draft = drafts.get(position);
            stored.add(new HoldoutCheck(UUID.randomUUID(), projectId, card.id(), HoldoutCheck.labelAt(position),
                    HoldoutCheck.Kind.fromWire(draft.kind()), HoldoutCheck.requireText(draft.text()), position, actor,
                    now, now));
        }
        quality.holdout().replace(card.id(), stored);
        return stored.stream().map(HoldoutCheckView::of).toList();
    }
}
