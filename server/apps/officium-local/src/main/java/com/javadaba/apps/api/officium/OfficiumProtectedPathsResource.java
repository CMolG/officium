package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.HeartbeatService;
import com.javadaba.contexts.officium.application.ProtectedPathsService;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.PathHold;
import com.javadaba.contexts.officium.domain.ProtectedPaths;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * The REST twin of the protected paths' operations (card://JAVA-2159): {@code projects.protectedPaths},
 * {@code projects.setProtectedPaths}, {@code cards.reportChangedPaths} and {@code cards.answerProtectedPaths}.
 */
@Path("/officium/v1/projects/{projectId}")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumProtectedPathsResource {

    private final ProtectedPathsService service;
    private final AccountSessionCodec codec;
    private final HeartbeatService heartbeat;

    public OfficiumProtectedPathsResource(ProtectedPathsService service, AccountSessionCodec codec,
            HeartbeatService heartbeat) {
        this.service = service;
        this.codec = codec;
        this.heartbeat = heartbeat;
    }

    /** The account of a session cookie, or of the machine's heartbeat token when there is no cookie: the hook and
     *  the autoloop's reader hold only the token. */
    private UUID accountOf(String session, String authorization) {
        if (session != null || authorization == null) {
            return OfficiumSession.require(codec, session).accountId();
        }
        return heartbeat.accountFor(authorization.regionMatches(true, 0, "Bearer ", 0, 7)
                ? authorization.substring(7).strip()
                : null);
    }

    @GET
    @Path("/protected-paths")
    public ProtectedPathsService.SettingsView get(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization, @PathParam("projectId") UUID projectId) {
        return service.get(accountOf(session, authorization), projectId);
    }

    /** Owner, a person only, under {@code expectedVersion}. */
    @PUT
    @Path("/protected-paths")
    @Consumes(MediaType.APPLICATION_JSON)
    public ProtectedPathsService.SettingsView set(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, SetRequest body) {
        AccountSession account = OfficiumSession.require(codec, session);
        return service.set(account.accountId(), projectId, body.enabled(), body.entries(), body.expectedVersion(),
                OfficiumSession.actorOf(account));
    }

    @POST
    @Path("/cards/{card}/changed-paths")
    @Consumes(MediaType.APPLICATION_JSON)
    public ProtectedPathsService.Report report(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization, @PathParam("projectId") UUID projectId,
            @PathParam("card") String card, ReportRequest body) {
        UUID accountId = accountOf(session, authorization);
        Actor actor = session != null || authorization == null
                ? OfficiumSession.actorOf(OfficiumSession.require(codec, session))
                : Actor.agent(accountId, "Autoloop", null);
        return service.report(accountId, projectId, card, body.paths() == null ? List.of() : body.paths(),
                body.truncated(), PathHold.Source.INTEGRATE, body.head(), actor);
    }

    /** A person's answer: {@code allow} or {@code sendBack}. */
    @POST
    @Path("/cards/{card}/protected-paths/answer")
    @Consumes(MediaType.APPLICATION_JSON)
    public PathHold answer(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("card") String card, AnswerRequest body) {
        AccountSession account = OfficiumSession.require(codec, session);
        return service.answer(account.accountId(), projectId, card, body.answer(), body.note(),
                OfficiumSession.actorOf(account));
    }

    public record SetRequest(int expectedVersion, boolean enabled, List<ProtectedPaths.Input> entries) {
    }

    public record ReportRequest(List<String> paths, String head, boolean truncated) {
    }

    public record AnswerRequest(String answer, String note) {
    }
}
