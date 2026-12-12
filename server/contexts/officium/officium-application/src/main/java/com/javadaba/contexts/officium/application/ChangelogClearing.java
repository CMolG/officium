package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.ChangelogEntry;
import com.javadaba.contexts.officium.domain.DocsStatus;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Priority;
import com.javadaba.contexts.officium.domain.Project;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.Sprint;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.ChangelogClearingRepository;
import com.javadaba.contexts.officium.domain.ports.ChangelogRepository;
import com.javadaba.contexts.officium.domain.ports.SprintRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Keeps the documentation changelog clearing itself (JAVA-2212). A project that turns it on gets ONE routine
 * {@code ai} card, "Clear the documentation changelog", open while entries are pending; the loop takes it like any
 * card, reads each change, marks the entry, and closes it. Recording stays the GitHub App's job; this only makes
 * clearing work the loop is handed. It never gates Completed: it is a card like any other.
 */
@ApplicationScoped
public class ChangelogClearing {

    /** The name the board acts under. */
    public static final String AGENT_NAME = "Officium changelog clearing";
    static final String KEY_PREFIX = "changelog-clearing:";
    /** The entries one run clears at most, so a session's context stays bounded. */
    static final int BATCH = 15;
    static final Duration STALE = Duration.ofHours(24);

    private static final Logger LOG = Logger.getLogger(ChangelogClearing.class);
    private static final int MAX_ROUNDS = 1000;
    private static final int PAGE = 500;

    private final ChangelogClearingRepository settings;
    private final ChangelogRepository changelog;
    private final CardService cardService;
    private final CardRepository cards;
    private final SprintRepository sprints;
    private final ProjectAccessGuard guard;
    private final Clock clock;

    @Inject
    public ChangelogClearing(ChangelogClearingRepository settings, ChangelogRepository changelog,
            CardService cardService, CardRepository cards, SprintRepository sprints, ProjectAccessGuard guard) {
        this(settings, changelog, cardService, cards, sprints, guard, Clock.systemUTC());
    }

    ChangelogClearing(ChangelogClearingRepository settings, ChangelogRepository changelog, CardService cardService,
            CardRepository cards, SprintRepository sprints, ProjectAccessGuard guard, Clock clock) {
        this.settings = settings;
        this.changelog = changelog;
        this.cardService = cardService;
        this.cards = cards;
        this.sprints = sprints;
        this.guard = guard;
        this.clock = clock;
    }

    /** {@code {enabled, version, updatedAt}}; no row reads as off, version 0. */
    public record SettingsView(boolean enabled, int version, Instant updatedAt) {
    }

    public SettingsView get(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return view(projectId);
    }

    /** Turns clearing on or off under {@code expectedVersion}; the owner only. Turning it on opens the card now. */
    public SettingsView set(UUID accountId, UUID projectId, boolean enabled, int expectedVersion, Actor actor) {
        Project project = guard.requireAtLeast(projectId, accountId, Role.OWNER).project();
        SettingsView current = view(projectId);
        if (current.version() != expectedVersion
                || !settings.saveIfVersion(projectId, enabled, actor, expectedVersion, Instant.now(clock))) {
            throw new OfficiumException("version_conflict",
                    "The project's changelog clearing changed since you last read it (version "
                            + view(projectId).version() + ")",
                    409);
        }
        if (enabled) {
            ensure(project);
        }
        return view(projectId);
    }

    /**
     * The project's one open clearing card, created when entries are pending. Never throws: the GitHub webhook that
     * records a merge must answer 2xx whatever happens here.
     */
    public void ensure(Project project) {
        try {
            if (!view(project.id()).enabled()) {
                return;
            }
            List<ChangelogEntry> pending = pending(project.id());
            if (pending.isEmpty()) {
                return;
            }
            Card latest = latest(project.id());
            if (latest != null && !latest.status().closed()) {
                raise(project, latest, pending);
                return;
            }
            create(project, pending, nextKey(latest));
        } catch (RuntimeException ex) {
            LOG.warnf("The changelog clearing card of %s was not ensured: %s", project.id(), ex.getMessage());
        }
    }

    /**
     * A clearing card moved to Done with its batch still pending was closed unread: it goes back to To do, with the
     * reason. Entries newer than the card belong to the next card, which {@link #ensure} opens.
     */
    public void afterMove(Project project, UUID cardId) {
        try {
            Card card = cards.findById(project.id(), cardId).orElse(null);
            if (card == null || card.clientKey() == null || !card.clientKey().startsWith(KEY_PREFIX)) {
                return;
            }
            if (card.status() == Status.DONE && !unread(project.id(), card).isEmpty()) {
                Actor actor = Actor.agent(project.ownerAccountId(), AGENT_NAME);
                cardService.move(project.ownerAccountId(), project.id(), cardId, card.version(), Status.TODO, 0,
                        actor);
                LOG.infof("%s was closed with unread entries and reopened", card.key());
                return;
            }
            if (card.status().closed()) {
                ensure(project);
            }
        } catch (RuntimeException ex) {
            LOG.warnf("The clearing card %s was not rechecked: %s", cardId, ex.getMessage());
        }
    }

    /** The entries this card's batch covers and nobody has marked: the oldest {@link #BATCH} before it was made. */
    List<ChangelogEntry> unread(UUID projectId, Card card) {
        return pending(projectId).stream().filter(entry -> entry.recordedAt().isBefore(card.createdAt()))
                .limit(BATCH).toList();
    }

    /** Pending entries, oldest first. */
    private List<ChangelogEntry> pending(UUID projectId) {
        return changelog.list(projectId, DocsStatus.PENDING, PAGE).stream()
                .sorted(Comparator.comparing(ChangelogEntry::recordedAt)).toList();
    }

    private void raise(Project project, Card open, List<ChangelogEntry> pending) {
        if (priorityFor(pending) == Priority.SUPER_HIGH && open.priority() != Priority.SUPER_HIGH) {
            cardService.update(project.ownerAccountId(), project.id(), open.id(), open.version(),
                    new CardService.CardEdit(null, null, null, Priority.SUPER_HIGH, null, null, null, null, null),
                    Actor.agent(project.ownerAccountId(), AGENT_NAME));
        }
    }

    private Priority priorityFor(List<ChangelogEntry> pending) {
        Instant oldest = pending.get(0).recordedAt();
        return oldest.isBefore(Instant.now(clock).minus(STALE)) ? Priority.SUPER_HIGH : Priority.HIGH;
    }

    private void create(Project project, List<ChangelogEntry> pending, String clientKey) {
        UUID sprintId = sprints.findActive(project.id()).map(Sprint::id).orElse(null);
        CardService.NewCard card = new CardService.NewCard("Clear the documentation changelog",
                description(pending.size()), null, Status.TODO, priorityFor(pending), Executor.AI, Category.ROUTINE,
                0.0, null, List.of("documentation", "changelog"), List.of(), List.of(), List.of(),
                clientKey, sprintId);
        cardService.create(project.ownerAccountId(), project.id(), card,
                Actor.agent(project.ownerAccountId(), AGENT_NAME));
    }

    /** The newest clearing card of the project, open or closed; null when none was ever made. */
    private Card latest(UUID projectId) {
        Card latest = null;
        for (int round = 1; round <= MAX_ROUNDS; round++) {
            Card found = cards.findByClientKey(projectId, KEY_PREFIX + round).orElse(null);
            if (found == null) {
                return latest;
            }
            latest = found;
        }
        return latest;
    }

    /** The next round's key, from the one card {@link #latest} read: two ensures that read the same state name the same key. */
    private static String nextKey(Card latest) {
        int round = latest == null ? 0 : Integer.parseInt(latest.clientKey().substring(KEY_PREFIX.length()));
        if (round >= MAX_ROUNDS) {
            throw new IllegalStateException("Too many changelog clearing cards in " + latest.projectId());
        }
        return KEY_PREFIX + (round + 1);
    }

    private SettingsView view(UUID projectId) {
        return settings.find(projectId).map(s -> new SettingsView(s.enabled(), s.version(), s.updatedAt()))
                .orElse(new SettingsView(false, 0, null));
    }

    private static String description(int pending) {
        return String.join("\n",
                "The documentation changelog has " + pending + " pending " + (pending == 1 ? "entry" : "entries")
                        + ". Clear the oldest " + BATCH + " at most in this run.",
                "",
                "Runbook: the built-in documentation page `documentation`, section \"Clearing the changelog\".",
                "",
                "- `docs.changelog.list {status: \"pending\"}`, oldest first.",
                "- For each entry read the change (its `url`), fix the stale pages, then `docs.changelog.mark`: "
                        + "`updated` with the pages, or `reviewed` when no page needs it. Never mark an entry you did "
                        + "not read.",
                "- Comment what you read and changed (`Verified against:` the code), then move this card to Done. "
                        + "Moving it to Done with its batch still pending reopens it.",
                "- More left than " + BATCH + ": the board opens the next card when this one closes.");
    }
}
