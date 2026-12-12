package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.MetricsService;
import com.javadaba.contexts.officium.application.StartContextReport;
import com.javadaba.contexts.officium.domain.OfficiumException;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/**
 * {@code metrics.startContext}'s REST twin (card://JAVA-1854): the start contexts of a project's sessions and the
 * alarms the context canary raised, for a member of the project.
 */
@Path("/officium/v1/projects/{id}/start-context")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumStartContextResource {

    private final MetricsService metrics;
    private final AccountSessionCodec codec;

    public OfficiumStartContextResource(MetricsService metrics, AccountSessionCodec codec) {
        this.metrics = metrics;
        this.codec = codec;
    }

    @GET
    public StartContextReport.View startContext(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("id") UUID id, @QueryParam("machine") String machine, @QueryParam("kind") String kind,
            @QueryParam("from") String from, @QueryParam("to") String to) {
        UUID accountId = OfficiumSession.require(codec, session).accountId();
        return metrics.startContext(accountId, id, machine, kind, date(from, "from"), date(to, "to"));
    }

    private static LocalDate date(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException ex) {
            throw OfficiumException.badRequest("invalid_" + field, field + " must be yyyy-mm-dd");
        }
    }
}
