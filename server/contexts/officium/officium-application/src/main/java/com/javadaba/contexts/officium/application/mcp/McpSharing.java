package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.ProjectSharingSettings;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/** Whether the project's viewers see who works its cards (JAVA-1929): {@code projects.sharing} and {@code projects.setSharing}. */
final class McpSharing {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpSharing() {
    }

    static List<McpOperation<OfficiumCaller>> operations(ProjectSharingSettings sharing) {
        return List.of(
                new McpOperation<>("projects.sharing",
                        "Whether the project shows who works its cards to its viewers: `showWho` false hides the "
                                + "assignees, agent names and machines from every viewer's answers (members "
                                + "still see them). `version` is what projects.setSharing expects (0: never set, "
                                + "shown). Any member reads it.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                        Map.of("projectId", EX_PROJECT),
                        (caller, params) -> sharing.get(caller.accountId(), McpParams.uuid(params, "projectId"))),
                new McpOperation<>("projects.setSharing",
                        "(Owner only) Sets whether the project's viewers see who works its cards. "
                                + "`expectedVersion` is the one projects.sharing returned (`version_conflict` "
                                + "otherwise, carrying the current value).",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "showWho", McpSchemas.bool(),
                                "expectedVersion", McpSchemas.integer()),
                                List.of("projectId", "showWho", "expectedVersion")),
                        Map.of("projectId", EX_PROJECT, "showWho", false, "expectedVersion", 0),
                        (caller, params) -> sharing.set(caller.accountId(), McpParams.uuid(params, "projectId"),
                                params.path("showWho").asBoolean(true), McpParams.integer(params, "expectedVersion", 0),
                                caller.actor())));
    }
}
