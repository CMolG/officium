package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.WakeReasonSettings;
import com.javadaba.contexts.officium.domain.WakeReasons;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * {@code /officium/v1/projects/{projectId}/wake-reasons}: the REST twin of {@code projects.wakeReasons} and
 * {@code projects.setWakeReasons} (JAVA-1831). A session here is a person, so a card written over REST is never
 * refused for naming no reason; only an agent over MCP is.
 */
@Path("/officium/v1/projects/{projectId}/wake-reasons")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumWakeReasonsResource {

    private final WakeReasonSettings settings;
    private final AccountSessionCodec codec;

    public OfficiumWakeReasonsResource(WakeReasonSettings settings, AccountSessionCodec codec) {
        this.settings = settings;
        this.codec = codec;
    }

    @GET
    public WakeReasonSettings.SettingsView get(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return settings.get(OfficiumSession.require(codec, session).accountId(), projectId);
    }

    /** Replaces the list under {@code expectedVersion}; owner only. */
    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public WakeReasonSettings.SettingsView set(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, ReasonsRequest request) {
        AccountSession account = OfficiumSession.require(codec, session);
        List<WakeReasons.Reason> reasons = request.reasons() == null
                ? List.of()
                : request.reasons().stream().map(r -> new WakeReasons.Reason(r.id(), r.name(), r.hint())).toList();
        return settings.set(account.accountId(), projectId, reasons, request.expectedVersion(),
                OfficiumSession.actorOf(account));
    }

    public record ReasonsRequest(int expectedVersion, List<ReasonRequest> reasons) {
    }

    public record ReasonRequest(String id, String name, String hint) {
    }
}
