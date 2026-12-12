package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.ProjectCapability;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ProjectCapabilityRepository {
    /** Atomic replacement by project and ID. Identical content retains its revision. */
    ProjectCapability upsert(UUID projectId, String id, Map<String, Object> manifest);
    List<ProjectCapability> list(UUID projectId);
}
