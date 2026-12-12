package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.DocPublicLinkService;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * {@code /officium/v1/projects/{projectId}/docs/{path}/public-link} (JAVA-807, contract §8.7): whether a page is
 * shared to the web. Members read it; owners and editors turn it on and off. The address is in the answer of
 * the {@code PUT} that creates the link and nowhere else, because only its hash is stored.
 */
@Path("/officium/v1/projects/{projectId}/docs/{path: .+}/public-link")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumDocPublicLinkResource {

    private final DocPublicLinkService links;
    private final AccountSessionCodec codec;

    public OfficiumDocPublicLinkResource(DocPublicLinkService links, AccountSessionCodec codec) {
        this.links = links;
        this.codec = codec;
    }

    @GET
    public DocPublicLinkService.State state(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("path") String path) {
        AccountSession account = OfficiumSession.require(codec, session);
        return links.state(account.accountId(), projectId, path);
    }

    @PUT
    public DocPublicLinkService.State enable(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("path") String path) {
        AccountSession account = OfficiumSession.require(codec, session);
        return links.enable(account.accountId(), projectId, path);
    }

    @DELETE
    public DocPublicLinkService.State disable(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("path") String path) {
        AccountSession account = OfficiumSession.require(codec, session);
        return links.disable(account.accountId(), projectId, path);
    }
}
