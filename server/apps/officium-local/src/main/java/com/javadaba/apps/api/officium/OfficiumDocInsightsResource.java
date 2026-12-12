package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.DocInsightsService;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * {@code GET /officium/v1/projects/{projectId}/docs/{path}/views} (JAVA-810, contract §8.21): how often the app
 * opened a page over the last 30 days, as anonymous daily counts. Any member who can read the page reads them;
 * in a project with fewer than three readers the answer carries no figure at all.
 */
@Path("/officium/v1/projects/{projectId}/docs/{path: .+}/views")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumDocInsightsResource {

    private final DocInsightsService insights;
    private final AccountSessionCodec codec;

    public OfficiumDocInsightsResource(DocInsightsService insights, AccountSessionCodec codec) {
        this.insights = insights;
        this.codec = codec;
    }

    @GET
    public DocInsightsService.Insights views(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("path") String path) {
        return insights.read(OfficiumSession.require(codec, session).accountId(), projectId, path);
    }
}
