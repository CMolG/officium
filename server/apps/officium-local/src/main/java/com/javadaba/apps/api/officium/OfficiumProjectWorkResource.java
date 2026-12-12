package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.AgentWorkView;
import com.javadaba.contexts.officium.application.SharedWork;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * Contract §4.1: the cards an agent is actively working on right now, with their live status lines, read without the
 * agent's name when the project hides who from its viewers (JAVA-1929). In-memory monitoring: never part of the card
 * or its history.
 */
@Path("/officium/v1/projects/{projectId}/cards/working")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumProjectWorkResource {

    private final SharedWork work;
    private final AccountSessionCodec codec;

    public OfficiumProjectWorkResource(SharedWork work, AccountSessionCodec codec) {
        this.work = work;
        this.codec = codec;
    }

    @GET
    public List<AgentWorkView> working(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return work.active(OfficiumSession.require(codec, session).accountId(), projectId);
    }
}
