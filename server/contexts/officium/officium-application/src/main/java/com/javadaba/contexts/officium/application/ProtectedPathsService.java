package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardRequest;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.PathHold;
import com.javadaba.contexts.officium.domain.ProtectedPaths;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.CardRequestRepository;
import com.javadaba.contexts.officium.domain.ports.ProtectedPathsRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Protected paths (card://JAVA-2159). The server judges: a reader (the push webhook, the autoloop's integrate) only
 * reports the paths a card's branch changed, {@link #observe} matches them against the project's list and opens one
 * hold with a request to the person. Setting the list and answering a hold are a person's: an agent actor, even on the
 * owner's account, is refused, because the list is the perimeter an agent may not move.
 */
@ApplicationScoped
public class ProtectedPathsService {

    private static final Set<Status> HOLDABLE = Set.of(Status.DOING, Status.READY, Status.REVIEW);

    private final ProtectedPathsRepository paths;
    private final CardRepository cards;
    private final CardRequestRepository requests;
    private final ProjectAccessGuard guard;
    private final ActivityPublisher activity;
    private final ProtectedPathsAnswer answers;
    private final Clock clock;

    @Inject
    public ProtectedPathsService(ProtectedPathsRepository paths, CardRepository cards,
            CardRequestRepository requests, ProjectAccessGuard guard, ActivityPublisher activity,
            ProtectedPathsAnswer answers) {
        this(paths, cards, requests, guard, activity, answers, Clock.systemUTC());
    }

    ProtectedPathsService(ProtectedPathsRepository paths, CardRepository cards, CardRequestRepository requests,
            ProjectAccessGuard guard, ActivityPublisher activity, ProtectedPathsAnswer answers, Clock clock) {
        this.paths = paths;
        this.cards = cards;
        this.requests = requests;
        this.guard = guard;
        this.activity = activity;
        this.answers = answers;
        this.clock = clock;
    }

    /** {@code {enabled, entries:[{glob, reason, regex}], version, updatedAt}}: what a member (or the hook) reads. */
    public record SettingsView(boolean enabled, List<ProtectedPaths.Entry> entries, int version, Instant updatedAt) {
    }

    /** What {@link #report} answers: whether the card is held, and why. */
    public record Report(boolean held, List<ProtectedPaths.Hit> hits, int more, String request) {
    }

    public SettingsView get(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return view(projectId);
    }

    /** Replaces the list under {@code expectedVersion}: the owner, and a person only. */
    public SettingsView set(UUID accountId, UUID projectId, boolean enabled, List<ProtectedPaths.Input> entries,
            int expectedVersion, Actor actor) {
        if (actor.kind() != ActorKind.PERSON) {
            throw OfficiumException.forbidden("protected_paths_person_only", "Only a person edits the protected paths");
        }
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        SettingsView current = view(projectId);
        if (current.version() != expectedVersion) {
            throw new PathsVersionConflictException(current);
        }
        Instant now = Instant.now(clock);
        if (!paths.saveIfVersion(projectId, ProtectedPaths.of(enabled, entries), actor, expectedVersion, now)) {
            throw new PathsVersionConflictException(view(projectId));
        }
        activity.record(projectId, null, null, actor, "project.protectedPaths", "Protected paths changed", now);
        activity.publish("project.protectedPaths", projectId, null, null, expectedVersion + 1, actor, now);
        return view(projectId);
    }

    /** A reader's report for a card named by key: member access, then {@link #observe}. */
    public Report report(UUID accountId, UUID projectId, String key, List<String> changed, boolean truncated,
            PathHold.Source source, String head, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        Card card = cards.findByKey(projectId, key).filter(found -> !found.deleted())
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No card " + key));
        return observe(card, changed, truncated, source, head, actor).map(hold -> new Report(true, hold.hits(),
                hold.more(), hold.describe())).orElse(new Report(false, List.of(), 0, null));
    }

    /**
     * Judges what a card's branch changed. Empty when the project has no list on, the card is not being worked, or
     * every hit is already allowed on this card; the open hold when one is, or the new one this report opened. A
     * truncated or forced push (the paths could not all be read) counts as a hit on every entry.
     */
    public Optional<PathHold> observe(Card card, List<String> changed, boolean truncated, PathHold.Source source,
            String head, Actor reporter) {
        ProtectedPaths list = paths.settings(card.projectId()).map(ProtectedPathsRepository.Stored::paths)
                .orElse(ProtectedPaths.OFF);
        if (!list.enabled() || !HOLDABLE.contains(card.status())) {
            return Optional.empty();
        }
        Optional<PathHold> existing = paths.openHold(card.id());
        if (existing.isPresent()) {
            return existing;
        }
        ProtectedPaths.Judgment judgment = truncated
                ? unreadable(list)
                : list.judge(changed, paths.allowed(card.id()));
        if (!judgment.held()) {
            return Optional.empty();
        }
        Instant now = Instant.now(clock);
        PathHold hold = PathHold.open(card.projectId(), card.id(), judgment, source, head, now);
        if (!paths.insertHold(hold)) {
            return paths.openHold(card.id());
        }
        requests.closeForCard(card.id(), now);
        requests.insert(CardRequest.openProtectedPaths(card.projectId(), card.id(),
                "The branch changed protected paths:\n\n" + hold.describe(), reporter, now));
        activity.record(card.projectId(), card.id(), card.key(), reporter, "card.pathHold",
                "Held: protected paths changed", now);
        return Optional.of(hold);
    }

    /** A person's {@code allow} or {@code sendBack} on the card's open hold. */
    public PathHold answer(UUID accountId, UUID projectId, String keyOrId, String answer, String note, Actor actor) {
        if (actor.kind() != ActorKind.PERSON) {
            throw OfficiumException.forbidden("request_person_only", "Only a person answers a protected paths hold");
        }
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        PathHold.Answer given = PathHold.Answer.fromWire(answer);
        Card card = cards.findByKey(projectId, keyOrId).or(() -> uuid(keyOrId).flatMap(id -> cards.findById(projectId,
                id))).filter(found -> !found.deleted())
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No card " + keyOrId));
        PathHold open = paths.openHold(card.id()).orElseThrow(() -> OfficiumException.conflict("path_hold_not_open",
                card.key() + " has no protected paths hold waiting on an answer"));
        Instant now = Instant.now(clock);
        PathHold answered = open.answered(given, CardRequest.note(note), now);
        if (!paths.saveAnswer(answered)) {
            throw OfficiumException.conflict("path_hold_answered", "This hold was answered already");
        }
        requests.live(projectId).stream()
                .filter(r -> r.cardId().equals(card.id()) && r.kind() == CardRequest.Kind.PROTECTED_PATHS)
                .forEach(r -> requests.close(r.id(), now));
        if (given == PathHold.Answer.ALLOW) {
            paths.allow(card.id(), open.hits().stream().map(ProtectedPaths.Hit::path).distinct().toList(), actor, now);
        } else {
            answers.sendBack(accountId, projectId, card, open, answered.note(), actor);
        }
        activity.record(projectId, card.id(), card.key(), actor, "card.pathHoldAnswered",
                "Protected paths hold: " + given.wire(), now);
        return answered;
    }

    /** The card's open hold: what the review exit refuses to leave while it stands. */
    public Optional<PathHold> openHold(UUID cardId) {
        return paths.openHold(cardId);
    }

    private static ProtectedPaths.Judgment unreadable(ProtectedPaths list) {
        List<ProtectedPaths.Hit> hits = list.entries().stream().limit(ProtectedPaths.HITS_MAX)
                .map(entry -> new ProtectedPaths.Hit("(the changed paths could not be read)", entry.glob(),
                        entry.reason()))
                .toList();
        return new ProtectedPaths.Judgment(hits, Math.max(0, list.entries().size() - hits.size()));
    }

    private static Optional<UUID> uuid(String text) {
        try {
            return Optional.of(UUID.fromString(text));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private SettingsView view(UUID projectId) {
        return paths.settings(projectId).map(stored -> new SettingsView(stored.paths().enabled(),
                stored.paths().entries(), stored.version(), stored.updatedAt()))
                .orElse(new SettingsView(false, List.of(), 0, null));
    }

    /** {@code 409 {error:"version_conflict", message, current:<SettingsView>}}. */
    public static class PathsVersionConflictException extends OfficiumException implements VersionConflict {

        private final SettingsView current;

        PathsVersionConflictException(SettingsView current) {
            super("version_conflict", "The project's protected paths changed since you last read them", 409);
            this.current = current;
        }

        @Override
        public SettingsView current() {
            return current;
        }
    }
}
