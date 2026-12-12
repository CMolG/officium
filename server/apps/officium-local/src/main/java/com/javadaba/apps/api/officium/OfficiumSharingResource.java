package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.ProjectSharingSettings;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/** {@code /officium/v1/projects/{projectId}/sharing}: the REST twin of {@code projects.sharing} and {@code projects.setSharing} (JAVA-1929). */
@Path("/officium/v1/projects/{projectId}/sharing")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumSharingResource {

    private final ProjectSharingSettings settings;
    private final AccountSessionCodec codec;

    public OfficiumSharingResource(ProjectSharingSettings settings, AccountSessionCodec codec) {
        this.settings = settings;
        this.codec = codec;
    }

    @GET
    public ProjectSharingSettings.SettingsView get(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return settings.get(OfficiumSession.require(codec, session).accountId(), projectId);
    }

    /** Sets the switch under {@code expectedVersion}; owner only, 409 with the current value on a stale one. */
    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public ProjectSharingSettings.SettingsView set(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, SharingRequest request) {
        AccountSession account = OfficiumSession.require(codec, session);
        return settings.set(account.accountId(), projectId, request.showWho(), request.expectedVersion(),
                OfficiumSession.actorOf(account));
    }

    public record SharingRequest(boolean showWho, int expectedVersion) {
    }
}
