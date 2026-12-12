package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.TelemetrySettingsService;
import com.javadaba.contexts.officium.domain.ports.TelemetryExporter;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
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
 * The REST twin of the trace export operations (card://JAVA-2160): {@code projects.telemetry},
 * {@code projects.setTelemetry}, {@code projects.deleteTelemetry} and {@code projects.testTelemetry}. Owner only.
 */
@Path("/officium/v1/projects/{projectId}/telemetry")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumTelemetryResource {

    private final TelemetrySettingsService telemetry;
    private final AccountSessionCodec codec;

    public OfficiumTelemetryResource(TelemetrySettingsService telemetry, AccountSessionCodec codec) {
        this.telemetry = telemetry;
        this.codec = codec;
    }

    @GET
    public TelemetrySettingsService.View get(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return telemetry.get(OfficiumSession.require(codec, session).accountId(), projectId);
    }

    /** {@code headers} omitted keeps the stored ones; {@code {}} clears them. */
    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public TelemetrySettingsService.View set(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, TelemetryRequest body) {
        return telemetry.set(OfficiumSession.require(codec, session).accountId(), projectId, body.endpoint(),
                body.headers());
    }

    @DELETE
    public TelemetrySettingsService.View delete(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        UUID account = OfficiumSession.require(codec, session).accountId();
        telemetry.delete(account, projectId);
        return telemetry.get(account, projectId);
    }

    @POST
    @Path("/test")
    public TelemetryExporter.Result test(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return telemetry.test(OfficiumSession.require(codec, session).accountId(), projectId);
    }

    public record TelemetryRequest(String endpoint, Map<String, String> headers) {
    }
}
