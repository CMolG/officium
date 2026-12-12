package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.MatrixOptionService;
import com.javadaba.contexts.officium.application.MatrixOptionViews.FitView;
import com.javadaba.contexts.officium.application.MatrixOptionViews.ImportView;
import com.javadaba.contexts.officium.application.MatrixOptionViews.OptionView;
import com.javadaba.contexts.officium.domain.MatrixOptionKind;
import com.javadaba.contexts.officium.domain.Phase;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * {@code /officium/v1/projects/{projectId}/role-matrix/options}: the REST twin of {@code projects.matrixOptions},
 * {@code projects.matrixOptionFit} and {@code projects.importMatrixOption} (card://JAVA-1925).
 */
@Path("/officium/v1/projects/{projectId}/role-matrix/options")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumMatrixOptionResource {

    private final MatrixOptionService options;
    private final AccountSessionCodec codec;

    public OfficiumMatrixOptionResource(MatrixOptionService options, AccountSessionCodec codec) {
        this.options = options;
        this.codec = codec;
    }

    @GET
    public List<OptionView> list(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return options.list(OfficiumSession.require(codec, session).accountId(), projectId).stream()
                .map(OptionView::of).toList();
    }

    /** Each phase with whether the item fits it and why; any reader of the project may ask. */
    @GET
    @Path("/fit")
    public List<FitView> fit(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @QueryParam("kind") String kind, @QueryParam("key") String key) {
        return options.fit(OfficiumSession.require(codec, session).accountId(), projectId,
                MatrixOptionKind.fromWire(kind), key).stream().map(FitView::of).toList();
    }

    /** Imports the item for a phase, owner only; {@code replace} lets an older version overwrite a newer one. */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public ImportView importOption(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, ImportRequest request) {
        AccountSession account = OfficiumSession.require(codec, session);
        return ImportView.of(options.importOption(account.accountId(), projectId,
                MatrixOptionKind.fromWire(request.kind()), request.key(), Phase.fromWire(request.phase()),
                request.replace(), OfficiumSession.actorOf(account)));
    }

    public record ImportRequest(String kind, String key, String phase, boolean replace) {
    }
}
