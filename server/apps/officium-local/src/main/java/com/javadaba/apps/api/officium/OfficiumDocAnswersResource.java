package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.DocAnswerService;
import com.javadaba.contexts.officium.domain.DocAnswer;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * JAVA-812: an AI answer over the project's published pages, asked only on request, and the vote on it. The
 * service holds the order (flag, access, plan, monthly cap, provider); the flag off answers 404, as if absent.
 */
@Path("/officium/v1/projects/{projectId}/docs/answers")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumDocAnswersResource {

    public record AskBody(String question) {
    }

    public record VoteBody(boolean helpful) {
    }

    private final DocAnswerService answers;
    private final AccountSessionCodec codec;

    public OfficiumDocAnswersResource(DocAnswerService answers, AccountSessionCodec codec) {
        this.answers = answers;
        this.codec = codec;
    }

    /** The web's probe: 204 when answers are on, the flag-off 404 (no control), 403 plan_required on a Free owner (the control points at Personal). */
    @GET
    public Response available(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        answers.probe(OfficiumSession.require(codec, session).accountId(), projectId);
        return Response.noContent().build();
    }

    @POST
    public DocAnswer ask(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, AskBody body) {
        return answers.ask(OfficiumSession.require(codec, session).accountId(), projectId,
                body == null ? null : body.question());
    }

    @PUT
    @Path("/{answerId}/vote")
    public Response vote(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("answerId") UUID answerId, VoteBody body) {
        answers.vote(OfficiumSession.require(codec, session).accountId(), projectId, answerId,
                body != null && body.helpful());
        return Response.noContent().build();
    }
}
