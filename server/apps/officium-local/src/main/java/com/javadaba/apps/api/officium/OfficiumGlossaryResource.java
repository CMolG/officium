package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.QualitySettingsService;
import com.javadaba.contexts.officium.application.TermService;
import com.javadaba.contexts.officium.application.TermView;
import com.javadaba.contexts.officium.domain.Term;
import com.javadaba.contexts.officium.domain.Term.Entry;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /officium/v1/projects/{projectId}/glossary}: the REST twin of {@code terms.list}, {@code terms.upsert} and
 * {@code terms.delete} (JAVA-1830). {@code GET} also says whether the project's writing checker is on.
 */
@Path("/officium/v1/projects/{projectId}/glossary")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumGlossaryResource {

    private final TermService terms;
    private final QualitySettingsService quality;
    private final AccountSessionCodec codec;

    public OfficiumGlossaryResource(TermService terms, QualitySettingsService quality, AccountSessionCodec codec) {
        this.terms = terms;
        this.quality = quality;
        this.codec = codec;
    }

    /** {@code {writingChecker, terms}}; any member. */
    @GET
    public Map<String, Object> get(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        List<Term> all = terms.list(OfficiumSession.require(codec, session).accountId(), projectId);
        Map<String, Object> view = new LinkedHashMap<>(TermView.list(all));
        view.put("writingChecker", quality.effective(projectId).writing().enabled());
        return view;
    }

    /** The bulk write: {@code {created, updated, unchanged, terms}}; an editor or the owner. */
    @PUT
    @Path("/terms")
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, Object> upsert(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, TermsRequest request) {
        AccountSession account = OfficiumSession.require(codec, session);
        List<Entry> entries = request.terms() == null
                ? List.of()
                : request.terms().stream()
                        .map(t -> new Entry(t.canonical(), t.kind(), t.category(), t.synonyms(), t.note(), t.owner(),
                                t.source(), t.expectedVersion()))
                        .toList();
        return TermView.result(terms.upsert(account.accountId(), projectId, entries,
                OfficiumSession.actorOf(account)));
    }

    @DELETE
    @Path("/terms/{canonical}")
    public Response delete(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("canonical") String canonical) {
        AccountSession account = OfficiumSession.require(codec, session);
        terms.delete(account.accountId(), projectId, canonical, OfficiumSession.actorOf(account));
        return Response.noContent().build();
    }

    public record TermsRequest(List<TermRequest> terms) {
    }

    public record TermRequest(String canonical, String kind, String category, List<String> synonyms, String note,
            String owner, String source, Integer expectedVersion) {
    }
}
