package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.SpendCapAdminService;
import com.javadaba.contexts.officium.application.SpendCapAnswerService;
import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.contexts.officium.domain.SpendStop;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.Map;
import java.util.UUID;

/**
 * The REST twin of the spend cap's operations (card://JAVA-2157): {@code projects.spendCaps} and
 * {@code projects.setSpendCaps}, {@code cards.spendCap} and {@code cards.setSpendCap}, {@code cards.answerSpendCap}.
 */
@Path("/officium/v1/projects/{projectId}")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumSpendCapResource {

    private final SpendCapAdminService admin;
    private final SpendCapAnswerService answers;
    private final AccountSessionCodec codec;

    public OfficiumSpendCapResource(SpendCapAdminService admin, SpendCapAnswerService answers,
            AccountSessionCodec codec) {
        this.admin = admin;
        this.answers = answers;
        this.codec = codec;
    }

    @GET
    @Path("/spend-caps")
    public SpendCapAdminService.SettingsView get(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return admin.get(OfficiumSession.require(codec, session).accountId(), projectId);
    }

    /** Owner only, under {@code expectedVersion}. */
    @PUT
    @Path("/spend-caps")
    @Consumes(MediaType.APPLICATION_JSON)
    public SpendCapAdminService.SettingsView set(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, CapsRequest body) {
        AccountSession account = OfficiumSession.require(codec, session);
        SpendCapSettings settings = new SpendCapSettings(body.enabled(),
                SpendCapSettings.Unit.fromWire(body.unit() == null ? "usd" : body.unit()), body.quotaUsd(),
                body.defaults() == null ? Map.of() : body.defaults());
        return admin.set(account.accountId(), projectId, settings, body.expectedVersion(),
                OfficiumSession.actorOf(account));
    }

    @GET
    @Path("/cards/{card}/spend-cap")
    public SpendCapAdminService.CardCapView cardCap(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("card") String card) {
        return admin.cardCap(OfficiumSession.require(codec, session).accountId(), projectId, card);
    }

    @PUT
    @Path("/cards/{card}/spend-cap")
    @Consumes(MediaType.APPLICATION_JSON)
    public SpendCapAdminService.CardCapView setCardCap(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("card") String card, CardCapRequest body) {
        AccountSession account = OfficiumSession.require(codec, session);
        return admin.setCardCap(account.accountId(), projectId, card, body.amount(), OfficiumSession.actorOf(account));
    }

    /** A person's answer: {@code raise} (with {@code cap}), {@code replan} or {@code reject} (with {@code reason}). */
    @POST
    @Path("/cards/{card}/spend-cap/answer")
    @Consumes(MediaType.APPLICATION_JSON)
    public SpendStop answer(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("card") String card, AnswerRequest body) {
        AccountSession account = OfficiumSession.require(codec, session);
        return answers.answer(account.accountId(), projectId, card,
                new SpendCapAnswerService.Answer(body.answer(), body.cap(), body.reason(), body.note()),
                OfficiumSession.actorOf(account));
    }

    public record CapsRequest(int expectedVersion, boolean enabled, String unit, Double quotaUsd,
            Map<String, Double> defaults) {
    }

    public record CardCapRequest(double amount) {
    }

    public record AnswerRequest(String answer, Double cap, String reason, String note) {
    }
}
