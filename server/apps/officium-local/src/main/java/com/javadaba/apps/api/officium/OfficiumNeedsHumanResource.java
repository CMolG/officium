package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.CardFormService;
import com.javadaba.contexts.officium.application.CardRequestService;
import com.javadaba.contexts.officium.application.CardService;
import com.javadaba.contexts.officium.application.NeedsHumanItems;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import java.util.UUID;

/**
 * {@code GET /officium/v1/projects/{projectId}/cards/needs-human} (JAVA-1133): the REST twin of
 * {@code cards.needsHuman}, the same answer -- the human cards, then the AI cards an agent waits on a
 * person for through an OPEN request.
 */
@Path("/officium/v1/projects/{projectId}/cards/needs-human")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumNeedsHumanResource {

    private final CardService cards;
    private final CardFormService cardForms;
    private final CardRequestService requests;
    private final AccountSessionCodec codec;

    public OfficiumNeedsHumanResource(CardService cards, CardFormService cardForms, CardRequestService requests,
            AccountSessionCodec codec) {
        this.cards = cards;
        this.cardForms = cardForms;
        this.requests = requests;
        this.codec = codec;
    }

    @GET
    public List<NeedsHumanItems.NeedsHumanItem> needsHuman(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @QueryParam("assignee") String assignee) {
        UUID accountId = OfficiumSession.require(codec, session).accountId();
        return NeedsHumanItems.list(cards, cardForms, requests, accountId, projectId, assignee);
    }
}
