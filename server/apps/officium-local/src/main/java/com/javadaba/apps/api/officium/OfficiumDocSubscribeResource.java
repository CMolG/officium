package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.DocSubscriptionService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * The per-page writes of {@link OfficiumDocSubscriptionResource}'s list (JAVA-814). They sit under the same
 * {@code /docs} class path as {@link OfficiumDocResource}: a route under {@code /docs/{path}} declared in a
 * class with a shorter path loses its {@code DELETE} to the page's own {@code DELETE /docs/{path}}.
 */
@Path("/officium/v1/projects/{projectId}/docs")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumDocSubscribeResource {

    private final DocSubscriptionService subscriptions;
    private final AccountSessionCodec codec;

    public OfficiumDocSubscribeResource(DocSubscriptionService subscriptions, AccountSessionCodec codec) {
        this.subscriptions = subscriptions;
        this.codec = codec;
    }

    /** 201 when this write made the subscription, 200 when it was already there. */
    @POST
    @Path("/{path: .+}:subscribe")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response subscribe(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("path") String path, SubscribeRequest request) {
        DocSubscriptionService.Subscribed result = subscriptions.subscribe(
                OfficiumSession.require(codec, session).accountId(), projectId, path,
                request == null ? null : request.kind());
        return Response.status(result.created() ? Response.Status.CREATED : Response.Status.OK)
                .entity(result.subscription()).build();
    }

    @DELETE
    @Path("/{path: .+}:subscribe")
    public Response unsubscribe(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("path") String path,
            @QueryParam("kind") String kind) {
        subscriptions.unsubscribe(OfficiumSession.require(codec, session).accountId(), projectId, path, kind);
        return Response.noContent().build();
    }

    public record SubscribeRequest(String kind) {
    }
}
