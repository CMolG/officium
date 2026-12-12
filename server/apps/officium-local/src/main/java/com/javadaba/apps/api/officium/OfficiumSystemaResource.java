package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.HeartbeatService;
import com.javadaba.contexts.officium.application.SystemaService;
import com.javadaba.contexts.officium.application.SystemaService.ArtifactSubmission;
import com.javadaba.contexts.officium.application.SystemaService.DomainSubmission;
import com.javadaba.contexts.officium.application.SystemaSweepService;
import com.javadaba.contexts.officium.application.SystemaVerdicts;
import com.javadaba.contexts.officium.domain.SystemaBranch;
import com.javadaba.contexts.officium.domain.SystemaComparison;
import com.javadaba.contexts.officium.domain.SystemaGate;
import com.javadaba.contexts.officium.domain.SystemaSnapshot;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The REST twin of the {@code systema.*} operations (card://JAVA-1601). A person's cookie or the machine's heartbeat
 * token: the autoloop's hook holds only the token.
 */
@Path("/officium/v1/projects/{projectId}/systema")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumSystemaResource {

    private final SystemaService systema;
    private final AccountSessionCodec codec;
    private final HeartbeatService heartbeat;
    private final SystemaSweepService sweeps;

    public OfficiumSystemaResource(SystemaService systema, AccountSessionCodec codec, HeartbeatService heartbeat,
            SystemaSweepService sweeps) {
        this.sweeps = sweeps;
        this.systema = systema;
        this.codec = codec;
        this.heartbeat = heartbeat;
    }

    private UUID accountOf(String session, String authorization) {
        if (session != null || authorization == null) {
            return OfficiumSession.require(codec, session).accountId();
        }
        return heartbeat.accountFor(authorization.regionMatches(true, 0, "Bearer ", 0, 7)
                ? authorization.substring(7).strip()
                : null);
    }

    @POST
    @Path("/branches")
    @Consumes(MediaType.APPLICATION_JSON)
    public SystemaBranch openBranch(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            OpenBranch body) {
        return systema.openBranch(accountOf(session, auth), projectId, body.name(), body.baseRef(), body.baseTree());
    }

    @GET
    @Path("/branches")
    public List<SystemaBranch> branches(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId) {
        return systema.listBranches(accountOf(session, auth), projectId);
    }

    @GET
    @Path("/branches/{name: .+}")
    public SystemaBranch branch(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @PathParam("name") String name) {
        return systema.getBranch(accountOf(session, auth), projectId, name);
    }

    @POST
    @Path("/branches:close")
    @Consumes(MediaType.APPLICATION_JSON)
    public SystemaBranch closeBranch(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            CloseBranch body) {
        return systema.closeBranch(accountOf(session, auth), projectId, body.name(), body.status(), body.mergeCommit(),
                body.mergeTree());
    }

    @POST
    @Path("/branches:recordSweep")
    @Consumes(MediaType.APPLICATION_JSON)
    public SystemaBranch recordSweep(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            RecordSweep body) {
        return systema.recordSweep(accountOf(session, auth), projectId, body.name(), body.sweepId(), body.baseRef(),
                body.baseSnapshotId(), body.changedModules() == null ? List.of() : body.changedModules(),
                SystemaGate.Thresholds.of(body.coverageDropPoints(), body.mutationScore(), body.noNewDuplicatedBlock(),
                        body.noNewComplexFunction()),
                body.requestId());
    }

    /** The Run sweep button: a person's click, answered 202 with the request (card://JAVA-1615). */
    @POST
    @Path("/branches:runSweep")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response runSweep(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, RunSweep body) {
        var account = OfficiumSession.require(codec, session);
        return Response.accepted(sweeps.request(account.accountId(), projectId, body == null ? null : body.branch(),
                OfficiumSession.actorOf(account))).build();
    }

    @GET
    @Path("/sweep-requests")
    public SystemaSweepService.Listing sweepRequests(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId) {
        return sweeps.list(accountOf(session, auth), projectId);
    }

    /** A runner that cannot run the sweep ends its request with the reason. */
    @POST
    @Path("/sweep-requests/{requestId}:fail")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> failSweep(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @PathParam("requestId") UUID requestId, Fail body) {
        return Map.of("failed", sweeps.fail(accountOf(session, auth), projectId, requestId,
                body == null ? null : body.reason()));
    }

    @GET
    @Path("/branches:verdicts")
    public List<SystemaVerdicts.BranchVerdict> verdicts(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId) {
        return systema.branchVerdicts(accountOf(session, auth), projectId);
    }

    @GET
    @Path("/snapshots:compare")
    public SystemaComparison.Result compare(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @QueryParam("baseline") UUID baseline, @QueryParam("sweep") UUID sweep) {
        return systema.compare(accountOf(session, auth), projectId, baseline, sweep);
    }

    @GET
    @Path("/history")
    public List<SystemaVerdicts.HistoryEntry> history(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @QueryParam("limit") Integer limit) {
        return systema.history(accountOf(session, auth), projectId, limit);
    }

    @POST
    @Path("/snapshots")
    @Consumes(MediaType.APPLICATION_JSON)
    public SystemaService.Started start(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            StartSnapshot body) {
        return systema.startSnapshot(accountOf(session, auth), projectId, body.ref(), body.tree(), body.machine());
    }

    @GET
    @Path("/snapshots")
    public List<SystemaSnapshot> snapshots(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @QueryParam("limit") Integer limit) {
        return systema.listSnapshots(accountOf(session, auth), projectId, limit);
    }

    @GET
    @Path("/snapshots:byTree")
    public Object byTree(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @QueryParam("tree") String tree) {
        Object found = systema.findByTree(accountOf(session, auth), projectId, tree);
        return found == null ? Map.of("snapshot", "none") : found;
    }

    @GET
    @Path("/snapshots/{snapshotId}")
    public SystemaService.SnapshotView snapshot(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @PathParam("snapshotId") UUID snapshotId) {
        return systema.getSnapshot(accountOf(session, auth), projectId, snapshotId);
    }

    @POST
    @Path("/snapshots/{snapshotId}:submit")
    @Consumes(MediaType.APPLICATION_JSON)
    public SystemaService.SnapshotView submit(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @PathParam("snapshotId") UUID snapshotId, Submit body) {
        return systema.submit(accountOf(session, auth), projectId, snapshotId, body.domains(), body.artifacts());
    }

    @POST
    @Path("/snapshots/{snapshotId}:complete")
    @Consumes(MediaType.APPLICATION_JSON)
    public SystemaSnapshot complete(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @PathParam("snapshotId") UUID snapshotId, Complete body) {
        Complete b = body == null ? new Complete(null, null) : body;
        return systema.complete(accountOf(session, auth), projectId, snapshotId, b.tokens() == null ? 0 : b.tokens(),
                b.minutes() == null ? 0 : b.minutes());
    }

    @POST
    @Path("/snapshots/{snapshotId}:fail")
    @Consumes(MediaType.APPLICATION_JSON)
    public SystemaSnapshot fail(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String auth, @PathParam("projectId") UUID projectId,
            @PathParam("snapshotId") UUID snapshotId, Fail body) {
        return systema.fail(accountOf(session, auth), projectId, snapshotId, body == null ? null : body.reason());
    }

    public record OpenBranch(String name, String baseRef, String baseTree) {
    }

    public record CloseBranch(String name, String status, String mergeCommit, String mergeTree) {
    }

    public record RecordSweep(String name, UUID sweepId, String baseRef, UUID baseSnapshotId,
            @Schema(description = "Supervisor sweep request UUID. "
                    + "Its verdict only completes this request. A retry of the same verdict is idempotent.") UUID requestId,
            List<String> changedModules,
            Double coverageDropPoints, Double mutationScore, Boolean noNewDuplicatedBlock,
            Boolean noNewComplexFunction) {
    }

    public record RunSweep(String branch) {
    }

    public record StartSnapshot(String ref, String tree, String machine) {
    }

    public record Submit(List<DomainSubmission> domains, List<ArtifactSubmission> artifacts) {
    }

    public record Complete(Long tokens, Integer minutes) {
    }

    public record Fail(String reason) {
    }
}
