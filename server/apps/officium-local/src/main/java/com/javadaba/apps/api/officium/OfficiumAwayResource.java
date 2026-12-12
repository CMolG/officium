package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.AwayService;
import com.javadaba.contexts.officium.application.AwayService.Leaving;
import com.javadaba.contexts.officium.application.AwayService.Status;
import com.javadaba.contexts.officium.domain.OfficiumException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

/**
 * The away mode and the projects home's return note and leaving-next list (card://JAVA-2394), the REST twins of
 * {@code away.*} and {@code home.leavingNext}. Personal: every route answers for the caller's own account.
 */
@Path("/officium/v1/me")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumAwayResource {

    /** The body of {@code PUT /me/away}: the date they are back, {@code YYYY-MM-DD}. */
    public record AwayRequest(String until) {
    }

    private final AwayService away;
    private final AccountSessionCodec codec;

    public OfficiumAwayResource(AwayService away, AccountSessionCodec codec) {
        this.away = away;
        this.codec = codec;
    }

    @GET
    @Path("/away")
    @Operation(summary = "Read your current Officium away status")
    public Status status(@CookieParam(OfficiumSession.COOKIE) String session) {
        return away.status(account(session));
    }

    @PUT
    @Path("/away")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Mark yourself away until a future UTC date")
    @APIResponse(responseCode = "400", description = "The return date is missing, malformed, or not after today")
    public Status set(@CookieParam(OfficiumSession.COOKIE) String session, AwayRequest request) {
        return away.set(account(session), parse(request));
    }

    @DELETE
    @Path("/away")
    @Operation(summary = "End your Officium away period early")
    public Status clear(@CookieParam(OfficiumSession.COOKIE) String session) {
        return away.clear(account(session));
    }

    /** The return note, once: reading it marks it seen, and a second read answers 204. */
    @GET
    @Path("/away/summary")
    @Operation(summary = "Consume your one-time away summary")
    @APIResponse(responseCode = "200", description = "An unseen return note", content = @Content(schema = @Schema(implementation = AwayService.Summary.class)))
    @APIResponse(responseCode = "204", description = "No unseen return note")
    public Response summary(@CookieParam(OfficiumSession.COOKIE) String session) {
        return away.summary(account(session)).map(Response::ok).orElseGet(Response::noContent)
                .header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }

    @GET
    @Path("/leaving-next")
    @Operation(summary = "List dated upcoming sprint ends in your Officium projects")
    public List<Leaving> leavingNext(@CookieParam(OfficiumSession.COOKIE) String session) {
        return away.leavingNext(account(session));
    }

    private UUID account(String session) {
        return OfficiumSession.require(codec, session).accountId();
    }

    private static LocalDate parse(AwayRequest request) {
        try {
            return request == null || request.until() == null ? null : LocalDate.parse(request.until());
        } catch (DateTimeParseException ex) {
            throw OfficiumException.badRequest("away_until_invalid", "Away until is a date as YYYY-MM-DD");
        }
    }
}
