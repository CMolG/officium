package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.CapabilityExecutionService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/** {@code /officium/v1/projects/{projectId}} capability executions (JAVA-1839): what was run on a card, and who can open it. */
@Path("/officium/v1/projects/{projectId}")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumCapabilityExecutionResource {

    private final CapabilityExecutionService executions;
    private final AccountSessionCodec codec;

    public OfficiumCapabilityExecutionResource(CapabilityExecutionService executions, AccountSessionCodec codec) {
        this.executions = executions;
        this.codec = codec;
    }

    @POST
    @Path("/cards/{key}/executions")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response record(@CookieParam(OfficiumSession.COOKIE) String session, @PathParam("projectId") UUID projectId,
            @PathParam("key") String key, CapabilityExecutionService.Report report) {
        AccountSession account = OfficiumSession.require(codec, session);
        return Response.status(201)
                .entity(executions.record(projectId, key, report, OfficiumSession.actorOf(account))).build();
    }

    @GET
    @Path("/cards/{key}/executions")
    public List<CapabilityExecutionService.View> ofCard(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("key") String key,
            @QueryParam("limit") Integer limit) {
        return executions.list(projectId, OfficiumSession.require(codec, session).accountId(), key, limit);
    }

    @GET
    @Path("/executions")
    public List<CapabilityExecutionService.View> ofProject(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @QueryParam("limit") Integer limit) {
        return executions.list(projectId, OfficiumSession.require(codec, session).accountId(), null, limit);
    }
}
