package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.DocSubscriptionService;
import com.javadaba.contexts.officium.application.DocSubscriptionView;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * A person's subscriptions to documentation pages and collections (JAVA-814): the bell on a page, and the
 * list behind it. Everything here is the caller's alone; any member has it, a viewer included. Like
 * {@code docs:starred}, the router matches the colon as sent.
 */
@Path("/officium/v1/projects/{projectId}")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumDocSubscriptionResource {

    private final DocSubscriptionService subscriptions;
    private final AccountSessionCodec codec;

    public OfficiumDocSubscriptionResource(DocSubscriptionService subscriptions, AccountSessionCodec codec) {
        this.subscriptions = subscriptions;
        this.codec = codec;
    }

    @GET
    @Path("/docs:subscriptions")
    public List<DocSubscriptionView> list(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return subscriptions.list(OfficiumSession.require(codec, session).accountId(), projectId);
    }
}
