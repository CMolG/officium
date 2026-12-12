package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.DocSubscriptionService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/**
 * A person's subscriptions to documentation pages and collections (JAVA-814), the twins of the web's bell. Their
 * own class because {@link OfficiumMcpRegistry} is at its size allowance. Handlers read the service lazily, so
 * the registry test can build the table with none.
 */
final class McpDocSubscriptions {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpDocSubscriptions() {
    }

    static List<McpOperation<OfficiumCaller>> operations(DocSubscriptionService subscriptions) {
        return List.of(
                new McpOperation<>("docs.subscriptions",
                        "The pages and collections the caller subscribed to: each with its `kind` "
                                + "(page|collection), where it sits now (`path`), `name`, `reason` (manual|mention|"
                                + "reply|comment) and `createdAt`. A subscription brings a notice to the caller's "
                                + "inbox when the page is edited or commented on. Personal: nobody reads another "
                                + "person's.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                        Map.of("projectId", EX_PROJECT),
                        (caller, params) -> subscriptions.list(caller.accountId(),
                                McpParams.uuid(params, "projectId"))),
                new McpOperation<>("docs.subscribe",
                        "Subscribes the caller (any member, a viewer too) to a page, or with `kind: collection` to "
                                + "a first-level collection and every page in it. Idempotent: `created` says "
                                + "whether this call made it. Pages under `officium/` answer "
                                + "`builtin_doc_read_only`.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "path", McpSchemas.string(),
                                "kind", McpSchemas.stringEnum("page", "collection")), List.of("projectId", "path")),
                        Map.of("projectId", EX_PROJECT, "path", "procedures/deploy"),
                        (caller, params) -> {
                            DocSubscriptionService.Subscribed result = subscriptions.subscribe(caller.accountId(),
                                    McpParams.uuid(params, "projectId"), McpParams.requiredString(params, "path"),
                                    McpParams.string(params, "kind", null));
                            return Map.of("subscription", result.subscription(), "created", result.created());
                        }),
                new McpOperation<>("docs.unsubscribe",
                        "Removes the caller's subscription. Idempotent: `unsubscribed` says whether there was one.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "path", McpSchemas.string(),
                                "kind", McpSchemas.stringEnum("page", "collection")), List.of("projectId", "path")),
                        Map.of("projectId", EX_PROJECT, "path", "procedures/deploy"),
                        (caller, params) -> Map.of("unsubscribed", subscriptions.unsubscribe(caller.accountId(),
                                McpParams.uuid(params, "projectId"), McpParams.requiredString(params, "path"),
                                McpParams.string(params, "kind", null)))));
    }
}
