package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.CardRequest;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.RejectionRules;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.SpendStop;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardRequestRepository;
import com.javadaba.contexts.officium.domain.ports.SpendCapRepository;
import com.javadaba.contexts.officium.domain.ports.SpendStopRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * A person's answer to a card stopped at its spend cap (card://JAVA-2157, decision 5): raise the cap (the card stays
 * in Doing and the loop resumes it on its branch), plan it again (back to Refine, with the spend in a comment), or
 * reject it (a reason from the closed list). Only a person answers, and only an open stop takes one.
 */
@ApplicationScoped
public class SpendCapAnswerService {

    /** What the person sent: the answer's wire id, the new cap for a raise, and a reason or note for the others. */
    public record Answer(String answer, Double cap, String reason, String note) {
    }

    private final SpendStopRepository stops;
    private final SpendCapRepository caps;
    private final CardRequestRepository requests;
    private final CardService cards;
    private final CardCommentService comments;
    private final ProjectAccessGuard guard;
    private final Clock clock;

    @Inject
    public SpendCapAnswerService(SpendStopRepository stops, SpendCapRepository caps, CardRequestRepository requests,
            CardService cards, CardCommentService comments, ProjectAccessGuard guard) {
        this(stops, caps, requests, cards, comments, guard, Clock.systemUTC());
    }

    SpendCapAnswerService(SpendStopRepository stops, SpendCapRepository caps, CardRequestRepository requests,
            CardService cards, CardCommentService comments, ProjectAccessGuard guard, Clock clock) {
        this.stops = stops;
        this.caps = caps;
        this.requests = requests;
        this.cards = cards;
        this.comments = comments;
        this.guard = guard;
        this.clock = clock;
    }

    public SpendStop answer(UUID accountId, UUID projectId, String keyOrId, Answer given, Actor actor) {
        if (actor.kind() != ActorKind.PERSON) {
            throw OfficiumException.forbidden("spend_cap_person_only", "Only a person answers a spend cap stop");
        }
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        CardView card = cards.get(accountId, projectId, keyOrId);
        SpendStop open = stops.openFor(card.id()).orElseThrow(() -> OfficiumException.conflict("spend_stop_not_open",
                card.key() + " has no spend cap stop waiting on an answer"));
        Instant now = Instant.now(clock);
        SpendStop.Answer kind = SpendStop.Answer.fromWire(given.answer());
        SpendStop answered = open.answered(kind, given.cap(), now);
        if (!stops.save(answered)) {
            throw OfficiumException.conflict("spend_stop_answered", "This stop was answered already");
        }
        switch (kind) {
            case RAISE -> caps.setCardCap(card.id(), given.cap(), actor, now);
            case REPLAN -> replan(accountId, projectId, card, open, given.note(), actor);
            case REJECT -> cards.move(accountId, projectId, card.id(), card.version(), Status.REJECTED, 0,
                    new RejectionRules.Request(given.reason(), noteOr(given.note(), open), null), actor);
        }
        closeRequest(projectId, card.id(), now);
        return answered;
    }

    private void replan(UUID accountId, UUID projectId, CardView card, SpendStop stop, String note, Actor actor) {
        comments.add(accountId, projectId, card.key(), "Planned again after the spend cap: " + noteOr(note, stop),
                actor);
        cards.move(accountId, projectId, card.id(), cards.get(accountId, projectId, card.key()).version(),
                Status.REFINE, 0, actor);
    }

    private static String noteOr(String note, SpendStop stop) {
        String said = note == null || note.isBlank() ? "" : " " + note.strip();
        return "Stopped at the spend cap (spent " + stop.spent() + " of " + stop.cap() + ")." + said;
    }

    private void closeRequest(UUID projectId, UUID cardId, Instant now) {
        requests.live(projectId).stream()
                .filter(r -> r.cardId().equals(cardId) && r.kind() == CardRequest.Kind.SPEND_CAP)
                .forEach(r -> requests.close(r.id(), now));
    }
}
