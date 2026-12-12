package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.HomeMetricsService;
import com.javadaba.contexts.officium.application.HomeMetricsService.Glance;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.Map;
import java.util.UUID;

/**
 * {@code projects.glance}'s REST twin (card://JAVA-1927): one tile per project the caller can see. Its own class
 * because the literal {@code glance} has to outrank {@code /projects/{id}}.
 */
@Path("/officium/v1/projects/glance")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumProjectGlanceResource {

    private final HomeMetricsService home;
    private final AccountSessionCodec codec;

    public OfficiumProjectGlanceResource(HomeMetricsService home, AccountSessionCodec codec) {
        this.home = home;
        this.codec = codec;
    }

    @GET
    public Map<UUID, Glance> glances(@CookieParam(OfficiumSession.COOKIE) String session) {
        return home.glances(OfficiumSession.require(codec, session).accountId());
    }
}
