package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.CapabilityRule;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.ports.CapabilityRuleRepository;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.List;
import java.util.HashSet;
import java.util.UUID;

@ApplicationScoped
public class CapabilityRuleSettings {
    private final CapabilityRuleRepository repository;
    private final ProjectAccessGuard guard;
    private final RoleCatalog catalog;
    private final ActivityPublisher activity;

    @Inject
    public CapabilityRuleSettings(CapabilityRuleRepository repository, ProjectAccessGuard guard,
            RoleCatalog catalog, ActivityPublisher activity) {
        this.repository = repository;
        this.guard = guard;
        this.catalog = catalog;
        this.activity = activity;
    }

    public record View(List<CapabilityRule> rules, int version, Instant updatedAt) {
    }

    public View get(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return view(projectId);
    }

    public View set(UUID accountId, UUID projectId, List<CapabilityRule> rules, int expectedVersion, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        if (view(projectId).version() != expectedVersion) {
            throw new Conflict(view(projectId));
        }
        if (rules == null || rules.size() > 50) {
            throw CapabilityRule.invalid("rules", "Supply at most 50 rules");
        }
        var names = new HashSet<String>();
        var known = catalog.capabilities(projectId).stream().map(RoleCatalog.CapabilityContent::key).toList();
        for (CapabilityRule rule : rules) {
            if (rule == null) {
                throw CapabilityRule.invalid("rules", "A rule cannot be null");
            }
            if (!names.add(rule.name())) {
                throw CapabilityRule.invalid("name", "Rule names must be unique");
            }
            if (!known.contains(rule.capability())) {
                throw CapabilityRule.invalid("capability", "Unknown catalog key: " + rule.capability());
            }
        }
        Instant now = Instant.now();
        if (!repository.saveIfVersion(projectId, List.copyOf(rules), actor, expectedVersion, now)) {
            throw new Conflict(view(projectId));
        }
        activity.record(projectId, null, null, actor, "project.capabilityRules", "Capability rules changed", now);
        activity.publish("project.capabilityRules", projectId, null, null, expectedVersion + 1, actor, now);
        return view(projectId);
    }

    private View view(UUID projectId) {
        return repository.find(projectId).map(s -> new View(s.rules(), s.version(), s.updatedAt()))
                .orElse(new View(List.of(), 0, null));
    }

    public static class Conflict extends OfficiumException implements VersionConflict {
        private final View current;
        Conflict(View current) {
            super("version_conflict", "Capability rules changed. Reload the saved rules before saving again.", 409);
            this.current = current;
        }
        @Override
        public View current() {
            return current;
        }
    }
}
