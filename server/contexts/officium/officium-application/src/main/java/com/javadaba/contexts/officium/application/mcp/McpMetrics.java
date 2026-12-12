package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.application.MetricsService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/** {@code metrics.get}, out of {@link OfficiumMcpRegistry}, which is at its size allowance (card://JAVA-1524). */
final class McpMetrics {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";

    private McpMetrics() {
    }

    static List<McpOperation<OfficiumCaller>> operations(MetricsService metrics) {
        return List.of(new McpOperation<>("metrics.get",
                "A project's Contributions for a period (contract §8.3): cards delivered (first arrival at review "
                        + "or later), hours (imputed from agent runs vs typed), who delivered what, mean cycle time "
                        + "and logged hours per category, and the longest-open cards. productProgress groups cards "
                        + "still in Done by last entry, with lifetime product token totals, coverage and known defects. "
                        + "goal-revenue and goal-visibility tags describe intent only. Tokens come from sessions: "
                        + "`tokenCoverage` says how many deliveries and agent hours recorded them, and the per-card "
                        + "token figures average over those deliveries only. `tokens.cost` and each contributor's `usd` estimate "
                        + "what the usage would cost at API list prices (card://JAVA-1777); `unpricedModels` names what it could not price. Give `from`/`to` "
                        + "(yyyy-mm-dd, inclusive) or a `sprintId`; to compare two periods, call it twice. `groupBy` "
                        + "(point, profile, category, phase, role, model, effort, mods, toolTier, workflow, harness, "
                        + "release, builder, reviewer) adds `executionPoints` (card://JAVA-2193): the period's agent phase runs grouped by "
                        + "that dimension of the execution point, with runs, cards, executed-vs-configured "
                        + "`mismatches` and the first-time pass of each group; a run with no value is under `unknown`. "
                        + "`builder` and `reviewer` count each review under the run that built the card (its last "
                        + "agent action-phase run before the review) or the run that reviewed it, keyed provider/model/"
                        + "effort/profile; a review with no such run is under `unknown`. A first-time pass is a card's "
                        + "first review, approved, the same in `profiles` and `executionPoints`. `groupBy: assignment` "
                        + "answers `assignments` instead of `executionPoints` (card://JAVA-2964): one group per "
                        + "`<builder provider>/<builder model> -> <reviewer provider>/<reviewer model>`, read from the same two runs "
                        + "as `builder` and `reviewer`, `unknown` when either is missing. Each group has reviews, firstTime, "
                        + "firstTimePass, rounds, approvals (laid on the pair of the card's last approving review), "
                        + "loopAgentHours and approvalsPerSlotHour (a time entry goes to the card's first review at or "
                        + "after the entry started, `unknown` after the last), usd with unpricedModels and tokenCoverage over "
                        + "those entries, and escapedDefects (laid on the pair that approved the origin card); each count summed over "
                        + "all groups equals the project-wide figure. `approvals` counts "
                        + "cards whose first arrival at deploy or done falls in the period (`delivered` counts "
                        + "arrivals at review); `approvalsPerSlotHour` divides them by `loopAgentHours`; `rounds` "
                        + "gives the reviews, approvals and send-backs of each card's 1st, 2nd and 3rd-or-later review "
                        + "(card://JAVA-2844).",
                McpOperation.READ, "officium:read",
                McpSchemas.schema(
                        Map.of("projectId", McpSchemas.string(), "from", McpSchemas.string(), "to", McpSchemas.string(),
                                "sprintId", McpSchemas.string(), "groupBy", McpSchemas.string()),
                        List.of("projectId")),
                Map.of("projectId", EX_PROJECT, "from", "2026-09-14", "to", "2026-09-20"),
                (caller, params) -> metrics.metrics(caller.accountId(), McpParams.uuid(params, "projectId"),
                        OfficiumMcpRegistry.date(params, "from"), OfficiumMcpRegistry.date(params, "to"),
                        McpParams.optionalUuid(params, "sprintId"), McpParams.string(params, "groupBy", null))),
                new McpOperation<>("metrics.startContext",
                        "The start context of loop and interactive sessions (card://JAVA-1854): per session the tokens its "
                                + "first model call carried, the client version and the tool surface per MCP server; per "
                                + "(machine, kind) the median over the window; and the alarms the context canary raised "
                                + "(newest three sessions against the median of the up to 20 before them; rule on "
                                + "doc://history/plans/2026-10-23-officium-cost-quality-autonomy). Optional `machine`, `kind` "
                                + "(loop or interactive), `from`/`to` (yyyy-mm-dd, inclusive; default the last 30 days).",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "machine", McpSchemas.string(),
                                "kind", McpSchemas.string(), "from", McpSchemas.string(), "to", McpSchemas.string()),
                                List.of("projectId")),
                        Map.of("projectId", EX_PROJECT, "kind", "loop"),
                        (caller, params) -> metrics.startContext(caller.accountId(),
                                McpParams.uuid(params, "projectId"),
                                McpParams.string(params, "machine", null), McpParams.string(params, "kind", null),
                                OfficiumMcpRegistry.date(params, "from"), OfficiumMcpRegistry.date(params, "to"))),
                new McpOperation<>("value.get",
                        "A project's value report for a month (card://JAVA-1047): the cards delivered, the agent hours and "
                                + "how many of them ran with nobody at the keyboard, the tokens at API prices, the cost per "
                                + "delivered card and the value per subscription dollar. `unpricedModels` names the models "
                                + "without a price, which are left out of the value. Give `month` (yyyy-mm); the month before "
                                + "it is beside it.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "month", McpSchemas.string()),
                                List.of("projectId", "month")),
                        Map.of("projectId", EX_PROJECT, "month", "2026-09"),
                        (caller, params) -> metrics.value(caller.accountId(), McpParams.uuid(params, "projectId"),
                                month(params))));
    }

    private static YearMonth month(JsonNode params) {
        try {
            return YearMonth.parse(McpParams.requiredString(params, "month"));
        } catch (DateTimeParseException ex) {
            throw OfficiumException.badRequest("invalid_month", "month must be yyyy-mm");
        }
    }
}
