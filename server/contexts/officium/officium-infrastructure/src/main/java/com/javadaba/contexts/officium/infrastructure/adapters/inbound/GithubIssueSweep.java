package com.javadaba.contexts.officium.infrastructure.adapters.inbound;

import com.javadaba.contexts.officium.application.github.GithubIssueDrain;
import com.javadaba.platform.scheduling.Cadence;
import com.javadaba.platform.scheduling.ScheduledRuns;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Duration;

/** Tells GitHub what each issue taken in by the intake lane now shows, every 15 seconds (JAVA-2158). */
@ApplicationScoped
public class GithubIssueSweep {

    private static final Cadence EVERY_15_SECONDS = Cadence.every(Duration.ofSeconds(15));

    private final GithubIssueDrain drain;
    private final ScheduledRuns runs;

    public GithubIssueSweep(GithubIssueDrain drain, ScheduledRuns runs) {
        this.drain = drain;
        this.runs = runs;
    }

    @Scheduled(identity = "officium-github-issues", every = "15s", delayed = "30s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void sweep() {
        runs.run("officium-github-issues", EVERY_15_SECONDS, drain::drain);
    }
}
