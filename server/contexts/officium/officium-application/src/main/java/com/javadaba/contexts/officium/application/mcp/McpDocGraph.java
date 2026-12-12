package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.DocGraphService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/** The link graph around a documentation page (JAVA-2245, contract §8.20). Its own class: the registry is full. */
final class McpDocGraph {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpDocGraph() {
    }

    /** The page's neighborhood: the link graph, and whether the page is shared to the web (a read, JAVA-807). */
    static List<McpOperation<OfficiumCaller>> operations(DocGraphService graphs,
            com.javadaba.contexts.officium.application.DocPublicLinkService links) {
        List<McpOperation<OfficiumCaller>> all = new java.util.ArrayList<>(graph(graphs));
        all.addAll(McpDocPublicLink.operations(links));
        return all;
    }

    private static List<McpOperation<OfficiumCaller>> graph(DocGraphService graphs) {
        return List.of(new McpOperation<>("docs.graph",
                "What the page at `path` links to and what links to it, as `nodes` (`path`, `title`, `state`, "
                        + "`missing`) and `edges` (`from`, `to`, `line`). `depth` is 1 or 2 (default 1, 3 answers "
                        + "`invalid_depth`); `direction` is `in`, `out` or `both` (default). Pages you cannot read "
                        + "follow docs.search: an in-link from one is left out, an out-link to one is a `missing` "
                        + "node with only the written path. Links through a moved path resolve to the page. At "
                        + "most 200 nodes: `truncated` says the rest was cut. Each page appears once, cycles "
                        + "included.",
                McpOperation.READ, "officium:read",
                McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "path", McpSchemas.string(), "depth",
                        McpSchemas.integer(), "direction", McpSchemas.string()), List.of("projectId", "path")),
                Map.of("projectId", EX_PROJECT, "path", "procedures/deploy"),
                (caller, params) -> graphs.graph(caller.accountId(), McpParams.uuid(params, "projectId"),
                        McpParams.requiredString(params, "path"), McpParams.integer(params, "depth", null),
                        McpParams.string(params, "direction", null))));
    }
}
