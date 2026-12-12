package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.CardRestrictionService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * {@code PUT /officium/v1/projects/{projectId}/cards/{keyOrId}/restriction} (card://JAVA-871): the REST twin of
 * {@code cards.setRestriction}. The project's owner lifts or restores a security card's restriction.
 */
@Path("/officium/v1/projects/{projectId}/cards/{keyOrId}/restriction")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class OfficiumCardRestrictionResource {

    private final CardRestrictionService restrictions;
    private final AccountSessionCodec codec;

    public OfficiumCardRestrictionResource(CardRestrictionService restrictions, AccountSessionCodec codec) {
        this.restrictions = restrictions;
        this.codec = codec;
    }

    @PUT
    public CardRestrictionService.RestrictionView set(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("keyOrId") String keyOrId, RestrictionRequest request) {
        AccountSession account = OfficiumSession.require(codec, session);
        return restrictions.set(account.accountId(), projectId, keyOrId, request.restricted(),
                OfficiumSession.actorOf(account));
    }

    /** {@code restricted}: true keeps (or puts back) the restriction, false lifts it. */
    public record RestrictionRequest(boolean restricted) {
    }
}
