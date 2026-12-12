package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.AwayService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Away mode and the home's return note and leaving-next list (card://JAVA-2394), the twins of {@code OfficiumAwayResource}. */
final class McpAway {

    private McpAway() {
    }

    static List<McpOperation<OfficiumCaller>> operations(AwayService away) {
        return List.of(
                new McpOperation<>("away.get",
                        "Whether you are away: `until` (the date you are back, null when you are not) and `since`. It ends "
                                + "by itself on that date. Away changes what the home shows you; agents are unaffected.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of(), List.of()),
                        Map.of(),
                        (caller, params) -> away.status(caller.accountId())),
                new McpOperation<>("away.set",
                        "Mark yourself away until a date after today (`until`, YYYY-MM-DD).",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(
                                Map.of("until", Map.of("type", "string", "description", "YYYY-MM-DD, after today")),
                                List.of("until")),
                        Map.of("until", "2026-12-01"),
                        (caller, params) -> away.set(caller.accountId(),
                                LocalDate.parse(McpParams.requiredString(params, "until")))),
                new McpOperation<>("away.clear",
                        "End your away period now. The return note is then owed once.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of(), List.of()),
                        Map.of(),
                        (caller, params) -> away.clear(caller.accountId())),
                new McpOperation<>("away.summary",
                        "The return note after an away period: `delivered`, `deliveredByAgents` and `waitingOnYou` "
                                + "and `waitingForReview` over the away window, or `summary: null`. Reading it marks it seen once.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of(), List.of()),
                        Map.of(),
                        (caller, params) -> java.util.Collections.singletonMap("summary",
                                away.summary(caller.accountId()).orElse(null))),
                new McpOperation<>("home.leavingNext",
                        "Stored end dates of upcoming active and planned sprints across your projects, soonest first "
                                + "(`kind` sprint-end, `date`, `state`).",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of(), List.of()),
                        Map.of(),
                        (caller, params) -> away.leavingNext(caller.accountId())));
    }
}
