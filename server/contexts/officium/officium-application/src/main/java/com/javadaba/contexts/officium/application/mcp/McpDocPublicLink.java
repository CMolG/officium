package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.DocPublicLinkService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/**
 * Whether a page is shared to the web (JAVA-807, contract §8.7). Read only on purpose: an agent must not widen
 * who can read a page, so no operation creates or turns off a public link; only a person does, on the web.
 */
final class McpDocPublicLink {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpDocPublicLink() {
    }

    static List<McpOperation<OfficiumCaller>> operations(DocPublicLinkService links) {
        return List.of(new McpOperation<>("docs.publicLink",
                "Whether the page at `path` is shared to the web through a public link: `{ enabled }`. Read only: "
                        + "a public link is created and turned off by a person on the web, never through MCP, and "
                        + "its address is never returned.",
                McpOperation.READ, "officium:read",
                McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "path", McpSchemas.string()),
                        List.of("projectId", "path")),
                Map.of("projectId", EX_PROJECT, "path", "procedures/deploy"),
                (caller, params) -> {
                    DocPublicLinkService.State state = links.state(caller.accountId(),
                            McpParams.uuid(params, "projectId"), McpParams.requiredString(params, "path"));
                    return Map.of("enabled", state.enabled());
                }));
    }
}
