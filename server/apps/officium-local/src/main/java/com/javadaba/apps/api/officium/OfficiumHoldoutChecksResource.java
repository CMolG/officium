package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.HoldoutCheckService;
import com.javadaba.contexts.officium.application.HoldoutCheckView;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * {@code PUT /officium/v1/projects/{id}/cards/{cardId}/holdout-checks} (card://JAVA-2156): replaces the card's holdout
 * checks, the REST twin of {@code cards.setHoldoutChecks}. They are read back with the card's detail, to whoever may see
 * them.
 */
@Path("/officium/v1/projects/{id}/cards/{cardId}/holdout-checks")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class OfficiumHoldoutChecksResource {

    private final HoldoutCheckService checks;
    private final AccountSessionCodec codec;

    public OfficiumHoldoutChecksResource(HoldoutCheckService checks, AccountSessionCodec codec) {
        this.checks = checks;
        this.codec = codec;
    }

    @PUT
    public List<HoldoutCheckView> replace(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("id") UUID id, @PathParam("cardId") String cardId, HoldoutChecksRequest request) {
        AccountSession account = OfficiumSession.require(codec, session);
        List<Check> given = request == null || request.checks() == null ? List.of() : request.checks();
        return checks.replace(account.accountId(), id, cardId,
                given.stream().map(c -> new HoldoutCheckService.Draft(c.kind(), c.text())).toList(),
                OfficiumSession.actorOf(account));
    }

    public record HoldoutChecksRequest(List<Check> checks) {
    }

    public record Check(String kind, String text) {
    }
}
