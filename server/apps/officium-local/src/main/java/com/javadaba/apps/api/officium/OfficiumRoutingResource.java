package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.RoutingService;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile;
import com.javadaba.contexts.officium.domain.routing.RoutingProfile;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * {@code /officium/v1/projects/{projectId}/routing/{profile}}: the REST twin of {@code routing.compile},
 * {@code routing.lockfiles} and {@code routing.move} (card://JAVA-2608), so the board's operations keep a route each.
 */
@Path("/officium/v1/projects/{projectId}/routing/{profile}")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumRoutingResource {

    private static final Set<String> MOVES = Set.of("canary", "active", "archived");

    private final RoutingService routing;
    private final AccountSessionCodec codec;

    public OfficiumRoutingResource(RoutingService routing, AccountSessionCodec codec) {
        this.routing = routing;
        this.codec = codec;
    }

    /** A dry run, or with {@code save: true} (owner) a stored candidate when anything changed. */
    @POST
    @Path("/compile")
    @Consumes(MediaType.APPLICATION_JSON)
    public RoutingService.CompileView compile(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("profile") String profile, CompileRequest request) {
        return routing.compile(OfficiumSession.require(codec, session).accountId(), projectId,
                RoutingProfile.fromWire(profile), request != null && request.save());
    }

    /** The profile's lockfiles, newest version first. */
    @GET
    @Path("/lockfiles")
    public List<RoutingLockfile> lockfiles(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("profile") String profile) {
        return routing.list(OfficiumSession.require(codec, session).accountId(), projectId,
                RoutingProfile.fromWire(profile));
    }

    /** Moves one lockfile along its lifecycle (owner): canary, active or archived. */
    @POST
    @Path("/lockfiles/{version}/move")
    @Consumes(MediaType.APPLICATION_JSON)
    public RoutingLockfile move(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("profile") String profile,
            @PathParam("version") String version, MoveRequest request) {
        String status = request == null || request.status() == null ? "" : request.status().strip();
        if (!MOVES.contains(status)) {
            throw OfficiumException.badRequest("invalid_params", "status is canary, active or archived");
        }
        RoutingLockfile.SemVer parsed;
        try {
            parsed = RoutingLockfile.SemVer.parse(version);
        } catch (IllegalArgumentException bad) {
            throw OfficiumException.badRequest("invalid_params", "version is MAJOR.MINOR.PATCH");
        }
        return routing.move(OfficiumSession.require(codec, session).accountId(), projectId,
                RoutingProfile.fromWire(profile), parsed,
                RoutingLockfile.Status.valueOf(status.toUpperCase(Locale.ROOT)));
    }

    public record CompileRequest(boolean save) {
    }

    public record MoveRequest(String status) {
    }
}
