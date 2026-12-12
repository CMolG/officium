package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.TermService;
import com.javadaba.contexts.officium.application.WritingService;
import com.javadaba.contexts.officium.domain.DocLint.Finding;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code POST /officium/v1/projects/{projectId}/writing-notes}: the REST twin of the {@code writing} notes a card
 * write carries over MCP (JAVA-1830), for the card's own screen (card://JAVA-2395). It checks the text the person just
 * saved with the project's checker, so the client holds no second one. Nothing is refused: with the checker off, or
 * nothing to say, {@code notes} is empty. Any member may ask.
 */
@Path("/officium/v1/projects/{projectId}/writing-notes")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumWritingNotesResource {

    private final WritingService writing;
    private final TermService terms;
    private final AccountSessionCodec codec;

    public OfficiumWritingNotesResource(WritingService writing, TermService terms, AccountSessionCodec codec) {
        this.writing = writing;
        this.terms = terms;
        this.codec = codec;
    }

    /** The texts by field name ({@code description}, {@code actionPlan}, {@code text}). */
    public record NotesRequest(Map<String, String> fields) {
    }

    public record Note(String field, String rule, int line, String message) {
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Map<String, List<Note>> check(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, NotesRequest request) {
        // The member check is the term store's own: reading the terms needs access to the project.
        terms.list(OfficiumSession.require(codec, session).accountId(), projectId);
        Map<String, String> fields = request == null || request.fields() == null ? Map.of() : request.fields();
        return Map.of("notes", fields.entrySet().stream()
                .flatMap(e -> writing.findings(projectId, e.getValue()).stream().map(f -> note(e.getKey(), f)))
                .toList());
    }

    private static Note note(String field, Finding finding) {
        return new Note(field, finding.rule(), finding.line(), finding.message());
    }
}
