package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.HomeMetricsService;
import com.javadaba.contexts.officium.application.HomeMetricsService.HomeFigures;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** {@code metrics.home}'s REST twin (card://JAVA-1927): the projects home's figures over the caller's projects. */
@Path("/officium/v1/metrics/home")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumHomeMetricsResource {

    private final HomeMetricsService home;
    private final AccountSessionCodec codec;

    public OfficiumHomeMetricsResource(HomeMetricsService home, AccountSessionCodec codec) {
        this.home = home;
        this.codec = codec;
    }

    @GET
    public HomeFigures figures(@CookieParam(OfficiumSession.COOKIE) String session) {
        return home.figures(OfficiumSession.require(codec, session).accountId());
    }
}
