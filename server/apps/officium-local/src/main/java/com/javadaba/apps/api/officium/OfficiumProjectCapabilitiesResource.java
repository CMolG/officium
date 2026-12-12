package com.javadaba.apps.api.officium;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.ProjectCapabilityService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import java.util.List;
import java.util.UUID;

@Path("/officium/v1/projects/{projectId}/capabilities")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumProjectCapabilitiesResource {
    private final ProjectCapabilityService capabilities;
    private final AccountSessionCodec codec;

    public OfficiumProjectCapabilitiesResource(ProjectCapabilityService capabilities, AccountSessionCodec codec) {
        this.capabilities = capabilities;
        this.codec = codec;
    }

    @GET
    @Operation(summary = "List catalog and project capabilities", description = "Project members read source, ID, content revision and the full manifest for each entry.")
    public Entries list(@CookieParam(OfficiumSession.COOKIE) String session, @PathParam("projectId") UUID projectId) {
        var account = OfficiumSession.require(codec, session);
        return new Entries(capabilities.list(projectId, account.accountId()));
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Register or revise a project capability", description = "Owners and editors submit {manifest}. Returns the saved entry. 400 capability_invalid includes every {path,message} in errors. 409 catalog_capability_protected protects catalog IDs. 401 requires a session, 403 read_only refuses viewers, 404 project_not_found hides inaccessible projects. Content revision differs from the manifest semantic version.")
    public ProjectCapabilityService.View upsert(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, ManifestRequest request) {
        var account = OfficiumSession.require(codec, session);
        return capabilities.upsert(projectId, OfficiumSession.actorOf(account),
                request == null ? null : request.manifest());
    }

    public record Entries(List<ProjectCapabilityService.View> items) {
    }
    public record ManifestRequest(JsonNode manifest) {
    }
}
