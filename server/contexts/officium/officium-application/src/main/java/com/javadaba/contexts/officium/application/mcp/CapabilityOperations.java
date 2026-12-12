package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.CapabilityExecutionService;
import com.javadaba.contexts.officium.application.ProjectCapabilityService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.stream.Stream;

/** Keeps the capability operation group behind one dependency of the registry. */
@Singleton
public final class CapabilityOperations {
    private final List<McpOperation<OfficiumCaller>> operations;

    @Inject
    public CapabilityOperations(CapabilityExecutionService executions, ProjectCapabilityService projectCapabilities) {
        operations = Stream.concat(McpCapabilityExecutions.operations(executions).stream(),
                McpProjectCapabilities.operations(projectCapabilities).stream()).toList();
    }

    List<McpOperation<OfficiumCaller>> operations() {
        return operations;
    }
}
