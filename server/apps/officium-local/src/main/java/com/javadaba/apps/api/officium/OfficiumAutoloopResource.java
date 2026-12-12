package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.AutoloopService;
import com.javadaba.contexts.officium.application.HeartbeatService;
import com.javadaba.contexts.officium.application.NextRunService;
import com.javadaba.contexts.officium.application.PhasedPick;
import com.javadaba.contexts.officium.application.RoutingService;
import com.javadaba.contexts.officium.application.SweepOrders;
import com.javadaba.contexts.officium.application.UnitContextService;
import com.javadaba.contexts.officium.domain.routing.LocalInventory;
import com.javadaba.contexts.officium.domain.routing.ModelProfile;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The autoloop's remote switch on a project (card://JAVA-1528): the supervisor beats with its machine's heartbeat
 * token, the board reads the state and queues {@code start} or {@code stop} with the person's session. The REST
 * twins of {@code autoloop.heartbeat}, {@code autoloop.status}, {@code autoloop.start} and {@code autoloop.stop}.
 */
@Path("/officium/v1/projects/{projectId}/autoloop")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumAutoloopResource {

    private static final String BEARER = "Bearer ";

    private final AutoloopService autoloops;
    private final HeartbeatService heartbeat;
    private final AccountSessionCodec codec;
    private final NextRunService nextRuns;
    private final UnitContextService unitContexts;
    private final RoutingService routing;

    public OfficiumAutoloopResource(AutoloopService autoloops, HeartbeatService heartbeat, AccountSessionCodec codec,
            NextRunService nextRuns, UnitContextService unitContexts, RoutingService routing) {
        this.autoloops = autoloops;
        this.heartbeat = heartbeat;
        this.codec = codec;
        this.nextRuns = nextRuns;
        this.unitContexts = unitContexts;
        this.routing = routing;
    }

    @GET
    public AutoloopService.StatusView status(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return autoloops.status(OfficiumSession.require(codec, session).accountId(), projectId);
    }

    /** {@code {"machine", "state", "slots"?, "target"?, "pause"?}} with the heartbeat token: answers {@code {command}}. */
    @POST
    @Path("/heartbeat")
    @Consumes(MediaType.APPLICATION_JSON)
    public AutoloopService.Order heartbeat(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, Beat beat) {
        UUID accountId = accountOf(authorization);
        Beat body = beat == null ? new Beat(null, null, null, null, null, null, null) : beat;
        return autoloops.heartbeat(accountId, projectId, body.machine(), body.state(), body.slots(), body.target(),
                body.pause(), body.accepts(), body.sweep(), Actor.agent(accountId, "Autoloop", body.machine()));
    }

    /**
     * The machine watcher's report (card://JAVA-2233), with the heartbeat token: {@code {machine, kind, phase, rung?,
     * since?}}. It stands on its own because a machine whose WSL hung cannot beat.
     */
    @POST
    @Path("/fault")
    @Consumes(MediaType.APPLICATION_JSON)
    public void fault(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, Fault fault) {
        UUID accountId = accountOf(authorization);
        Fault body = fault == null ? new Fault(null, null, null, null, null) : fault;
        autoloops.reportFault(accountId, projectId, body.machine(), body.kind(), body.phase(), body.rung(),
                body.since(), Actor.agent(accountId, "Autoloop watcher", body.machine()));
    }

    /**
     * The model and effort the next card asks for (card://JAVA-1587), with the heartbeat token: the supervisor starts a
     * slot's session on them, so no session is spent only on relaunching itself onto another model. All null when
     * nothing is eligible. {@code card} asks for that card's run instead, the card a slot holds (JAVA-1786);
     * {@code exclude} leaves out the comma-separated keys other slots of the machine hold; {@code phases} is the loop's
     * {@code --phases}, so a review-only loop is never started on a card it cannot take (card://JAVA-1890);
     * {@code envDown} lists the environments found down (suite names, {@code dev-api}): a review that needs one is not
     * handed out (card://JAVA-2851);
     * {@code machine} is the slot's, whose stale sessions end and whose own unfinished unit comes first (JAVA-2004).
     */
    @GET
    @Path("/next-run")
    public NextRunService.NextRun nextRun(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, @QueryParam("card") String card,
            @QueryParam("exclude") String exclude, @QueryParam("phases") String phases,
            @QueryParam("envDown") String envDown,
            @QueryParam("machine") String machine) {
        return nextRuns.next(accountOf(authorization), projectId, machine, card, keysOf(exclude),
                PhasedPick.parse(keysOf(phases)), Set.copyOf(keysOf(envDown)));
    }

    /**
     * The done gate (card://JAVA-2004), with the heartbeat token: whether the unit of the card a slot holds still has
     * work a session can do now. The loop's {@code done} is refused while it does.
     */
    @GET
    @Path("/unit")
    public NextRunService.UnitState unit(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, @QueryParam("card") String card) {
        UUID accountId = accountOf(authorization);
        if (card == null || card.isBlank()) {
            throw OfficiumException.badRequest("card_required", "Say which card: ?card=KEY");
        }
        return nextRuns.unitState(accountId, projectId, card);
    }

    /**
     * What a session reads before it works (card://JAVA-2604), with the heartbeat token: the unit's epic context pack
     * and the checkpoint it builds now, for the launcher to put in the session's prompt in cache order.
     */
    @GET
    @Path("/context")
    public UnitContextService.UnitContext context(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, @QueryParam("card") String card) {
        UUID accountId = accountOf(authorization);
        if (card == null || card.isBlank()) {
            throw OfficiumException.badRequest("card_required", "Say which card: ?card=KEY");
        }
        return unitContexts.of(accountId, projectId, card);
    }

    /**
     * This machine's overrides of the project's active routing lockfile (card://JAVA-2609), with the heartbeat token:
     * the body is what the machine can run (providers by name, never a key, and its local models with their measured
     * speed); 204 when the project has no active lockfile.
     */
    @POST
    @Path("/routing/overrides")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response routingOverrides(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, InventoryBody body) {
        UUID accountId = accountOf(authorization);
        InventoryBody inventory = body == null ? new InventoryBody(List.of(), List.of()) : body;
        LocalInventory local = new LocalInventory(java.util.Set.copyOf(inventory.providers() == null
                ? List.of()
                : inventory.providers()), inventory.local() == null
                        ? List.of()
                        : inventory.local().stream()
                                .map(m -> new LocalInventory.LocalModel(m.id(), m.runtime(), m.qCode(), m.qTool(),
                                        m.qReason(),
                                        m.ttftMs(), m.tps(), new ModelProfile.Capabilities(m.strictJson(), m.tools(),
                                                m.maxContext(), m.promptCaching())))
                                .toList());
        try {
            return routing.overrides(accountId, projectId, local).map(o -> Response.ok(o).build())
                    .orElseGet(() -> Response.noContent().build());
        } catch (IllegalArgumentException invalid) {
            throw OfficiumException.badRequest("invalid_inventory", invalid.getMessage());
        }
    }

    /** What a machine can run: providers by name, and local models with their speed measured on it. */
    public record InventoryBody(List<String> providers, List<LocalModelBody> local) {
    }

    public record LocalModelBody(String id, String runtime, double qCode, double qTool, double qReason, double ttftMs,
            double tps, boolean strictJson, boolean tools, int maxContext, boolean promptCaching) {
    }

    /**
     * A machine's claim on a unit (card://JAVA-2188), with the heartbeat token: 200 when it holds the unit after the
     * call (free, lapsed or already its own), 409 with the holder when another machine's lease is live.
     */
    @POST
    @Path("/claims")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response claim(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, ClaimRequest request) {
        UUID accountId = accountOf(authorization);
        if (request == null || blank(request.machine()) || blank(request.card())) {
            throw OfficiumException.badRequest("claim_incomplete", "Say which machine claims which card");
        }
        NextRunService.Claim claim = nextRuns.claim(accountId, projectId, request.machine(), request.card());
        return Response.status(claim.held() ? 200 : 409).entity(claim).build();
    }

    /** Puts a unit down; only the machine that holds it can. Idempotent. */
    @DELETE
    @Path("/claims/{card}")
    public Response unclaim(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            @PathParam("projectId") UUID projectId, @PathParam("card") String card,
            @QueryParam("machine") String machine) {
        UUID accountId = accountOf(authorization);
        if (blank(machine)) {
            throw OfficiumException.badRequest("machine_required", "Say which machine puts the unit down: ?machine=");
        }
        nextRuns.unclaim(accountId, projectId, machine, card);
        return Response.noContent().build();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static List<String> keysOf(String exclude) {
        return exclude == null
                ? List.of()
                : Arrays.stream(exclude.split(",")).map(String::strip).filter(key -> !key.isEmpty()).toList();
    }

    private UUID accountOf(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            throw new OfficiumException("invalid_token", "Call with the machine's heartbeat token", 401);
        }
        return heartbeat.accountFor(authorization.substring(BEARER.length()).strip());
    }

    @POST
    @Path("/start")
    public AutoloopService.StatusView start(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        AccountSession account = OfficiumSession.require(codec, session);
        return autoloops.start(account.accountId(), projectId, OfficiumSession.actorOf(account));
    }

    @POST
    @Path("/stop")
    public AutoloopService.StatusView stop(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        AccountSession account = OfficiumSession.require(codec, session);
        return autoloops.stop(account.accountId(), projectId, OfficiumSession.actorOf(account));
    }

    public record ClaimRequest(String machine, String card) {
    }

    public record Fault(String machine, String kind, String phase, String rung, Long since) {
    }

    /** {@code pause}: the slot and card whose heavy test run holds the machine (JAVA-2292); absent when none.
     * {@code accepts} lists what the loop can run ({@code systema.sweep}) and {@code sweep} how its last sweep order
     * went: {@code {requestId, state: running|failed, reason?}} (JAVA-1615). */
    public record Beat(String machine, String state, Integer slots, String target, AutoloopService.Pause pause,
            List<String> accepts, SweepOrders.Report sweep) {
    }
}
