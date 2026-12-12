package com.javadaba.contexts.officium.infrastructure.adapters.inbound;

import com.javadaba.contexts.officium.application.ColumnKeeper;
import com.javadaba.platform.scheduling.Cadence;
import com.javadaba.platform.scheduling.ScheduledRuns;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Duration;

/**
 * Returns to To do the In progress agent cards nobody works (card://JAVA-2221), within five minutes of their lapse.
 * Born turned on; the switch exists to turn it OFF.
 */
@ApplicationScoped
public class ColumnKeeperSweeper {

    private static final Logger LOG = Logger.getLogger(ColumnKeeperSweeper.class);
    private static final Cadence EVERY_5M = Cadence.every(Duration.ofMinutes(5));

    private final ColumnKeeper columns;
    private final ScheduledRuns runs;
    private final boolean enabled;

    public ColumnKeeperSweeper(ColumnKeeper columns, ScheduledRuns runs,
            @ConfigProperty(name = "officium.column-keeper.sweep.enabled", defaultValue = "true") boolean enabled) {
        this.columns = columns;
        this.runs = runs;
        this.enabled = enabled;
    }

    @Scheduled(identity = "officium-column-keeper-sweep", every = "5m", delayed = "2m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void sweep() {
        if (enabled) {
            runs.run("officium-column-keeper-sweep", EVERY_5M, this::returnLapsed);
        }
    }

    private void returnLapsed() {
        int returned = columns.returnLapsed();
        if (returned > 0) {
            LOG.debugf("officium column keeper sweep: %d card(s) returned to To do", returned);
        }
    }
}
