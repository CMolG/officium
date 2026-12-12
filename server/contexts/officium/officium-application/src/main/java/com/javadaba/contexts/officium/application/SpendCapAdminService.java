package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.contexts.officium.domain.SpendStop;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.ports.SpendCapRepository;
import com.javadaba.contexts.officium.domain.ports.SpendStopRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A project's spend caps and a card's cap override (card://JAVA-2157, decision 6): any member reads, only the owner
 * writes the project setting under its version (the {@link ExecutionModeSettings} pattern), and an editor sets a
 * card's override. No row reads as off, version 0, so a project that never set one runs exactly as before.
 */
@ApplicationScoped
public class SpendCapAdminService {

    private final SpendCapRepository caps;
    private final SpendStopRepository stops;
    private final CardService cards;
    private final ProjectAccessGuard guard;
    private final ActivityPublisher activity;
    private final Clock clock;

    @Inject
    public SpendCapAdminService(SpendCapRepository caps, SpendStopRepository stops, CardService cards,
            ProjectAccessGuard guard,
            ActivityPublisher activity) {
        this(caps, stops, cards, guard, activity, Clock.systemUTC());
    }

    SpendCapAdminService(SpendCapRepository caps, SpendStopRepository stops, CardService cards,
            ProjectAccessGuard guard,
            ActivityPublisher activity, Clock clock) {
        this.caps = caps;
        this.stops = stops;
        this.cards = cards;
        this.guard = guard;
        this.activity = activity;
        this.clock = clock;
    }

    /** {@code {enabled, unit, quotaUsd, defaults, version, updatedAt}}; version 0 is a project that never set it. */
    public record SettingsView(boolean enabled, String unit, Double quotaUsd, Map<String, Double> defaults,
            int version, Instant updatedAt) {
    }

    /** What a card's cap is: its own override, and the one in force (override, else its category's default). */
    public record CardCapView(String card, Double override, Double inForce, String unit, OpenStop openStop) {
    }

    /** The open stop of a card whose run reached the cap and nobody answered yet. */
    public record OpenStop(double spent, double cap, Instant stoppedAt) {
    }

    public SettingsView get(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return view(projectId);
    }

    public SettingsView set(UUID accountId, UUID projectId, SpendCapSettings settings, int expectedVersion,
            Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        SettingsView current = view(projectId);
        if (current.version() != expectedVersion) {
            throw new SpendCapVersionConflictException(current);
        }
        Instant now = Instant.now(clock);
        if (!caps.saveSettingsIfVersion(projectId, settings, actor, expectedVersion, now)) {
            throw new SpendCapVersionConflictException(view(projectId));
        }
        activity.record(projectId, null, null, actor, "project.spendCaps",
                "Spend caps " + (settings.enabled() ? "on (" + settings.unit().wire() + ")" : "off"), now);
        activity.publish("project.spendCaps", projectId, null, null, expectedVersion + 1, actor, now);
        return view(projectId);
    }

    public CardCapView cardCap(UUID accountId, UUID projectId, String keyOrId) {
        CardView card = cards.get(accountId, projectId, keyOrId);
        SpendCapSettings setting = caps.settings(projectId).map(SpendCapRepository.Stored::settings)
                .orElse(SpendCapSettings.OFF);
        Double override = caps.cardCap(card.id()).orElse(null);
        String category = card.category() == null ? "" : card.category();
        Double inForce = override != null
                ? override
                : setting.capFor(category, null).isPresent() ? setting.capFor(category, null).getAsDouble() : null;
        OpenStop open = stops.openFor(card.id()).map(SpendCapAdminService::openStop).orElse(null);
        return new CardCapView(card.key(), override, inForce, setting.unit().wire(), open);
    }

    public CardCapView setCardCap(UUID accountId, UUID projectId, String keyOrId, double amount, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        if (amount <= 0) {
            throw OfficiumException.badRequest("spend_cap_amount_invalid", "The cap must be above zero");
        }
        CardView card = cards.get(accountId, projectId, keyOrId);
        caps.setCardCap(card.id(), amount, actor, Instant.now(clock));
        return cardCap(accountId, projectId, card.key());
    }

    private static OpenStop openStop(SpendStop stop) {
        return new OpenStop(stop.spent(), stop.cap(), stop.stoppedAt());
    }

    private SettingsView view(UUID projectId) {
        return caps.settings(projectId)
                .map(s -> new SettingsView(s.settings().enabled(), s.settings().unit().wire(),
                        s.settings().quotaUsd(), s.settings().defaults(), s.version(), s.updatedAt()))
                .orElse(new SettingsView(false, SpendCapSettings.OFF.unit().wire(), null, Map.of(), 0, null));
    }

    /** {@code 409 {error:"version_conflict", message, current:<SettingsView>}}. */
    public static class SpendCapVersionConflictException extends OfficiumException implements VersionConflict {

        private final SettingsView current;

        SpendCapVersionConflictException(SettingsView current) {
            super("version_conflict", "The project's spend caps changed since you last read them", 409);
            this.current = current;
        }

        @Override
        public SettingsView current() {
            return current;
        }
    }
}
