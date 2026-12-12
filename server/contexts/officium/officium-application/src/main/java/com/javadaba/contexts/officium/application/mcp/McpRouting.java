package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.RoutingService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile;
import com.javadaba.contexts.officium.domain.routing.RoutingProfile;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;
import com.javadaba.platform.mcp.McpToolException;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** {@code routing.compile}, {@code routing.lockfiles} and {@code routing.move} (card://JAVA-2608). */
public final class McpRouting {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";
    private static final String[] PROFILES = {"eco", "standard", "quality", "speed"};

    private McpRouting() {
    }

    public static List<McpOperation<OfficiumCaller>> operations(RoutingService routing) {
        return List.of(compile(routing), lockfiles(routing), move(routing));
    }

    private static McpOperation<OfficiumCaller> compile(RoutingService routing) {
        return new McpOperation<>("routing.compile",
                "Compiles a routing profile (`eco`, `standard`, `quality`, `speed`) into a lockfile: per Role x Mod "
                        + "cell, the model to run and two fallbacks (another provider first), from the model "
                        + "registry, the Pareto frontier of quality, effective cost and latency, the profile's utility "
                        + "and the project's own first-pass outcomes (Q = (1 - g) Q_ext + g Q_int, g = N / (N + 50)). "
                        + "A cell keeps its model until a challenger wins by 7% three compiles running. The version is "
                        + "derived: MAJOR for a policy change, MINOR for a model moved, PATCH for fallbacks. "
                        + "`save: true` (owner) stores a changed one as a candidate; otherwise a dry run. A lockfile "
                        + "routing to a provisional model is not promotable.",
                McpOperation.READ, "officium:read",
                McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "profile", McpSchemas.stringEnum(PROFILES),
                        "save", McpSchemas.bool()), List.of("projectId", "profile")),
                Map.of("projectId", EX_PROJECT, "profile", "eco"),
                (caller, params) -> routing.compile(caller.accountId(), McpParams.uuid(params, "projectId"),
                        profile(params), params.path("save").asBoolean(false)));
    }

    private static McpOperation<OfficiumCaller> lockfiles(RoutingService routing) {
        return new McpOperation<>("routing.lockfiles",
                "The project's lockfiles of a routing profile, newest version first, each with its status "
                        + "(candidate, canary, active, archived), parent, anchor, hashes and cells.",
                McpOperation.READ, "officium:read",
                McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "profile", McpSchemas.stringEnum(PROFILES)),
                        List.of("projectId", "profile")),
                Map.of("projectId", EX_PROJECT, "profile", "eco"),
                (caller, params) -> routing.list(caller.accountId(), McpParams.uuid(params, "projectId"),
                        profile(params)));
    }

    private static McpOperation<OfficiumCaller> move(RoutingService routing) {
        return new McpOperation<>("routing.move",
                "Moves a lockfile along its lifecycle (owner): candidate -> canary -> active -> archived. Activating "
                        + "one archives the active one. A lockfile that routes to a provisional model cannot leave "
                        + "candidate (`lockfile_transition`); one another hand moved since you read it answers "
                        + "`lockfile_moved`.",
                McpOperation.WRITE, "officium:write",
                McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "profile", McpSchemas.stringEnum(PROFILES),
                        "version", McpSchemas.string(), "status",
                        McpSchemas.stringEnum("canary", "active", "archived")),
                        List.of("projectId", "profile", "version", "status")),
                Map.of("projectId", EX_PROJECT, "profile", "eco", "version", "1.0.0", "status", "canary"),
                (caller, params) -> {
                    RoutingLockfile.SemVer version;
                    try {
                        version = RoutingLockfile.SemVer.parse(McpParams.requiredString(params, "version"));
                    } catch (IllegalArgumentException bad) {
                        throw McpToolException.invalid("version is MAJOR.MINOR.PATCH", "/params/version");
                    }
                    return routing.move(caller.accountId(), McpParams.uuid(params, "projectId"), profile(params),
                            version, RoutingLockfile.Status.valueOf(
                                    McpParams.requiredString(params, "status").toUpperCase(Locale.ROOT)));
                });
    }

    private static RoutingProfile profile(com.fasterxml.jackson.databind.JsonNode params) {
        return RoutingProfile.fromWire(McpParams.requiredString(params, "profile"));
    }
}
