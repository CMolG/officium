package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.ports.ProjectSharingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Whether a project's viewers see who works its cards (JAVA-1929): any member reads the switch, only the owner flips
 * it, under its version. No row reads as shown, version 0, so a project that never set it behaves as before.
 */
@ApplicationScoped
public class ProjectSharingSettings {

    private final ProjectSharingRepository sharing;
    private final ProjectAccessGuard guard;
    private final ActivityPublisher activity;
    private final Clock clock;

    @Inject
    public ProjectSharingSettings(ProjectSharingRepository sharing, ProjectAccessGuard guard,
            ActivityPublisher activity) {
        this(sharing, guard, activity, Clock.systemUTC());
    }

    ProjectSharingSettings(ProjectSharingRepository sharing, ProjectAccessGuard guard, ActivityPublisher activity,
            Clock clock) {
        this.sharing = sharing;
        this.guard = guard;
        this.activity = activity;
        this.clock = clock;
    }

    public SettingsView get(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return view(projectId);
    }

    /** Sets the switch under {@code expectedVersion}; the owner only. */
    public SettingsView set(UUID accountId, UUID projectId, boolean showWho, int expectedVersion, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        SettingsView current = view(projectId);
        if (current.version() != expectedVersion) {
            throw new SharingVersionConflictException(current);
        }
        Instant now = Instant.now(clock);
        if (!sharing.saveIfVersion(projectId, showWho, actor, expectedVersion, now)) {
            throw new SharingVersionConflictException(view(projectId));
        }
        activity.record(projectId, null, null, actor, "project.sharing", "Sharing changed", now);
        activity.publish("project.sharing", projectId, null, null, expectedVersion + 1, actor, now);
        return view(projectId);
    }

    private SettingsView view(UUID projectId) {
        return sharing.find(projectId).map(s -> new SettingsView(s.showWho(), s.version(), s.updatedAt()))
                .orElse(new SettingsView(true, 0, null));
    }

    /** {@code {showWho, version, updatedAt}}: {@code showWho} false hides assignees and agents from viewers. */
    public record SettingsView(boolean showWho, int version, Instant updatedAt) {
    }

    /** {@code 409 {error:"version_conflict", message, current:<SettingsView>}}. */
    public static class SharingVersionConflictException extends OfficiumException implements VersionConflict {

        private final SettingsView current;

        SharingVersionConflictException(SettingsView current) {
            super("version_conflict", "The project's sharing changed since you last read it", 409);
            this.current = current;
        }

        @Override
        public SettingsView current() {
            return current;
        }
    }
}
