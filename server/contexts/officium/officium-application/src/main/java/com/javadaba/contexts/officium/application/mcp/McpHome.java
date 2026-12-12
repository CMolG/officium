package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.HomeMetricsService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/** The projects home's two reads (card://JAVA-1927), the twins of {@code OfficiumHomeMetricsResource}. */
final class McpHome {

    private McpHome() {
    }

    static List<McpOperation<OfficiumCaller>> operations(HomeMetricsService home) {
        return List.of(
                new McpOperation<>("metrics.home",
                        "The five figures of the projects home across every project you can see: `doneThisWeek` and "
                                + "`doneLastWeek` (cards delivered in the last 7 days and the 7 before; delivery is the "
                                + "first arrival at review or later), `cycleTimeDays` (median, first In progress to "
                                + "delivery, over the last 30 days), `agentShare` (percent of the week's deliveries "
                                + "made by an agent), `hoursThisSprint` (logged since the active sprint started) and "
                                + "`waitingOnYou` (cards that need a person). A figure with nothing to show is null.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of(), List.of()),
                        Map.of(),
                        (caller, params) -> home.figures(caller.accountId())),
                new McpOperation<>("projects.glance",
                        "One tile per project you can see, keyed by projectId: `sprintPercent` (share of the active "
                                + "sprint's cards that are finished, null with no sprint), `working` (cards an agent "
                                + "is running), `doing` and `review`.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of(), List.of()),
                        Map.of(),
                        (caller, params) -> home.glances(caller.accountId())));
    }
}
