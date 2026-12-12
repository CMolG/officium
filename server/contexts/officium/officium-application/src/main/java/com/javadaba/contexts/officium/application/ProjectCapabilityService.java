package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.CapabilityInvalid;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ProjectCapability;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.ProjectCapabilityRepository;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class ProjectCapabilityService {
    private final ProjectCapabilityRepository repository;
    private final ProjectAccessGuard guard;
    private final RoleCatalog catalog;
    private final CapabilityManifestValidator validator;
    private final ActivityPublisher activity;
    private final ObjectMapper json = new ObjectMapper();

    public ProjectCapabilityService(ProjectCapabilityRepository repository, ProjectAccessGuard guard,
            RoleCatalog catalog, CapabilityManifestValidator validator, ActivityPublisher activity) {
        this.repository = repository;
        this.guard = guard;
        this.catalog = catalog;
        this.validator = validator;
        this.activity = activity;
    }

    public record View(String source, String id, int revision, Map<String, Object> manifest) {
    }

    public View upsert(UUID projectId, com.javadaba.contexts.officium.domain.Actor actor, JsonNode manifest) {
        guard.requireAtLeast(projectId, actor.accountId(), Role.EDITOR);
        var errors = validator.errors(manifest, catalog);
        if (!errors.isEmpty()) {
            throw new CapabilityInvalid(errors);
        }
        String id = manifest.path("id").textValue();
        if (catalog.capabilities().stream().anyMatch(c -> c.key().equals(id))) {
            throw OfficiumException.conflict("catalog_capability_protected",
                    "Catalog capability IDs cannot be replaced");
        }
        Map<String, Object> value = json.convertValue(manifest, new TypeReference<Map<String, Object>>() {
        });
        ProjectCapability saved = repository.upsert(projectId, id, value);
        var now = java.time.Instant.now();
        activity.record(projectId, null, null, actor, "project.capability",
                "Saved capability " + id + " revision " + saved.revision(), now);
        activity.publish("project.capability", projectId, null, null, saved.revision(), actor, now);
        return view(saved);
    }

    public List<View> list(UUID projectId, UUID accountId) {
        guard.requireAccess(projectId, accountId);
        Map<String, View> combined = new LinkedHashMap<>();
        repository.list(projectId).forEach(c -> combined.put(c.id(), view(c)));
        catalog.capabilities().forEach(c -> combined.put(c.key(), new View("catalog", c.key(), c.version(), c.spec())));
        return combined.values().stream().sorted(Comparator.comparing(View::id)).toList();
    }

    private static View view(ProjectCapability capability) {
        return new View("project", capability.id(), capability.revision(), capability.manifest());
    }
}
