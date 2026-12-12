package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.WakeReasons;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.WakeReasonsRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A project's closed list of wake reasons (JAVA-1831): any member reads it, only the owner writes it under its
 * version. A reason an open human card still names cannot be removed. No row reads as an empty list (the check
 * is off), version 0.
 */
@ApplicationScoped
public class WakeReasonSettings {

    private final WakeReasonsRepository reasons;
    private final CardRepository cards;
    private final ProjectAccessGuard guard;
    private final ActivityPublisher activity;
    private final Clock clock;

    @Inject
    public WakeReasonSettings(WakeReasonsRepository reasons, CardRepository cards, ProjectAccessGuard guard,
            ActivityPublisher activity) {
        this(reasons, cards, guard, activity, Clock.systemUTC());
    }

    WakeReasonSettings(WakeReasonsRepository reasons, CardRepository cards, ProjectAccessGuard guard,
            ActivityPublisher activity, Clock clock) {
        this.reasons = reasons;
        this.cards = cards;
        this.guard = guard;
        this.activity = activity;
        this.clock = clock;
    }

    /** The list as the gate reads it, with no access check (the caller already passed one). */
    public WakeReasons.Listing list(UUID projectId) {
        return reasons.find(projectId).map(WakeReasonsRepository.Stored::list).orElse(WakeReasons.Listing.OFF);
    }

    public SettingsView get(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return view(projectId);
    }

    /** Replaces the list under {@code expectedVersion}; the owner only. */
    public SettingsView set(UUID accountId, UUID projectId, List<WakeReasons.Reason> input, int expectedVersion,
            Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        SettingsView current = view(projectId);
        if (current.version() != expectedVersion) {
            throw new WakeReasonsVersionConflictException(current);
        }
        WakeReasons.Listing list = WakeReasons.of(input);
        refuseRemovedInUse(projectId, current, list);
        Instant now = Instant.now(clock);
        if (!reasons.saveIfVersion(projectId, list, actor, expectedVersion, now)) {
            throw new WakeReasonsVersionConflictException(view(projectId));
        }
        activity.record(projectId, null, null, actor, "project.wakeReasons", "Wake reasons changed", now);
        activity.publish("project.wakeReasons", projectId, null, null, expectedVersion + 1, actor, now);
        return view(projectId);
    }

    private void refuseRemovedInUse(UUID projectId, SettingsView current, WakeReasons.Listing next) {
        for (ReasonView old : current.reasons()) {
            if (old.openCards() > 0 && WakeReasons.find(next, old.id()).isEmpty()) {
                String keys = cards.needsHuman(projectId, null).stream()
                        .filter(card -> WakeReasonViews.reasonOf(
                                new WakeReasons.Listing(List.of(new WakeReasons.Reason(old.id(), old.name(), ""))),
                                card) != null)
                        .map(Card::key).collect(Collectors.joining(", "));
                throw new OfficiumException("wake_reason_in_use", "Wake reason " + old.id() + " is named by open "
                        + "human cards (" + keys + "); move them to another reason first.", 409);
            }
        }
    }

    private SettingsView view(UUID projectId) {
        var stored = reasons.find(projectId);
        WakeReasons.Listing list = stored.map(WakeReasonsRepository.Stored::list).orElse(WakeReasons.Listing.OFF);
        List<Card> open = list.enabled() ? cards.needsHuman(projectId, null) : List.of();
        Map<String, Long> counts = open.stream().map(card -> WakeReasons.named(list, card.description()))
                .flatMap(java.util.Optional::stream)
                .collect(Collectors.groupingBy(WakeReasons.Reason::id, Collectors.counting()));
        List<String> unnamed = open.stream().filter(card -> WakeReasons.named(list, card.description()).isEmpty())
                .map(Card::key).toList();
        return new SettingsView(
                list.reasons().stream().map(r -> new ReasonView(r.id(), r.name(), r.hint(),
                        counts.getOrDefault(r.id(), 0L).intValue())).toList(),
                unnamed, stored.map(WakeReasonsRepository.Stored::version).orElse(0),
                stored.map(WakeReasonsRepository.Stored::updatedAt).orElse(null));
    }

    /** One listed reason and how many open human cards name it. */
    public record ReasonView(String id, String name, String hint, int openCards) {
    }

    /** {@code {reasons, unnamed, version, updatedAt}}; {@code unnamed} is the open human cards naming none. */
    public record SettingsView(List<ReasonView> reasons, List<String> unnamed, int version, Instant updatedAt) {
    }

    /** {@code 409 {error:"version_conflict", message, current:<SettingsView>}}. */
    public static class WakeReasonsVersionConflictException extends OfficiumException implements VersionConflict {

        private final SettingsView current;

        WakeReasonsVersionConflictException(SettingsView current) {
            super("version_conflict", "The project's wake reasons changed since you last read them", 409);
            this.current = current;
        }

        @Override
        public SettingsView current() {
            return current;
        }
    }
}
