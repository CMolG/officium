package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.AwayService;
import com.javadaba.contexts.officium.application.HomeMetricsService;
import jakarta.inject.Singleton;
import jakarta.inject.Inject;

/** The projects home's read services as one registry dependency: its figures and the away mode (JAVA-2394). */
@Singleton
public final class HomeReads {

    private final HomeMetricsService metrics;
    private final AwayService away;

    @Inject
    public HomeReads(HomeMetricsService metrics, AwayService away) {
        this.metrics = metrics;
        this.away = away;
    }

    HomeMetricsService metrics() {
        return metrics;
    }

    AwayService away() {
        return away;
    }
}
