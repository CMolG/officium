package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.ports.RoleCatalog.CapabilityContent;
import java.util.Map;

/** A project manifest's semantic version stays in the manifest, separately from its content revision. */
public record ProjectCapability(String id, int revision, Map<String, Object> manifest) {
    public ProjectCapability {
        manifest = Map.copyOf(manifest);
    }

    public CapabilityContent content() {
        return new CapabilityContent(id, revision, manifest);
    }
}
