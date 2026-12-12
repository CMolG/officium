package com.javadaba.contexts.officium.infrastructure.adapters.inbound;

import com.javadaba.contexts.officium.application.TelemetryExport;
import com.javadaba.platform.scheduling.Cadence;
import com.javadaba.platform.scheduling.ScheduledRuns;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;

/**
 * Sends the settled agent runs of every project with trace export on to its collector (card://JAVA-2160). Born on
 * (a project with no settings costs one empty read); the switch exists to turn it off.
 */
@ApplicationScoped
public class TelemetrySweeper {

    private static final Cadence EVERY_MINUTE = Cadence.every(Duration.ofMinutes(1));

    private final TelemetryExport export;
    private final ScheduledRuns runs;
    private final boolean enabled;

    public TelemetrySweeper(TelemetryExport export, ScheduledRuns runs,
            @ConfigProperty(name = "officium.telemetry.export.enabled", defaultValue = "true") boolean enabled) {
        this.export = export;
        this.runs = runs;
        this.enabled = enabled;
    }

    @Scheduled(identity = "officium-telemetry-export", every = "1m", delayed = "1m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void sweep() {
        if (enabled) {
            runs.run("officium-telemetry-export", EVERY_MINUTE, export::exportAll);
        }
    }
}
