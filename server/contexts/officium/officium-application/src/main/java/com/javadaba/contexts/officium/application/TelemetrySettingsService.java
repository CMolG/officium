package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.TelemetrySettings;
import com.javadaba.contexts.officium.domain.ports.TelemetryExporter;
import com.javadaba.contexts.officium.domain.ports.TelemetrySettingsRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A project's trace export settings (card://JAVA-2160): only the owner reads or writes them. The collector's
 * headers go in and never come out: a read names them and nothing more.
 */
@ApplicationScoped
public class TelemetrySettingsService {

    private final TelemetrySettingsRepository settings;
    private final TelemetryExporter exporter;
    private final ProjectAccessGuard guard;
    private final Clock clock;

    @Inject
    public TelemetrySettingsService(TelemetrySettingsRepository settings, TelemetryExporter exporter,
            ProjectAccessGuard guard) {
        this(settings, exporter, guard, Clock.systemUTC());
    }

    TelemetrySettingsService(TelemetrySettingsRepository settings, TelemetryExporter exporter,
            ProjectAccessGuard guard, Clock clock) {
        this.settings = settings;
        this.exporter = exporter;
        this.guard = guard;
        this.clock = clock;
    }

    /** {@code {enabled:false}} when off; otherwise the endpoint, the header names and the last delivery outcome. */
    public record View(boolean enabled, String endpoint, List<String> headerNames, Instant exportedUntil,
            Instant lastAttemptAt, Integer lastStatus, String lastError) {
    }

    public View get(UUID accountId, UUID projectId) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        return settings.find(projectId).map(TelemetrySettingsService::view).orElse(OFF);
    }

    /** @param headers null keeps the stored ones; an empty map clears them */
    public View set(UUID accountId, UUID projectId, String endpoint, Map<String, String> headers) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        if (endpoint == null || endpoint.isBlank()) {
            throw OfficiumException.badRequest("telemetry_endpoint_refused", "An endpoint is required");
        }
        String url = endpoint.strip();
        exporter.vet(url);
        TelemetrySettings before = settings.find(projectId).orElse(null);
        Map<String, String> kept = headers != null
                ? TelemetrySettings.validHeaders(headers)
                : before == null ? Map.of() : before.headers();
        Instant now = clock.instant();
        Instant watermark = before == null ? now : before.exportedUntil();
        TelemetrySettings saved = new TelemetrySettings(projectId, url, kept, watermark,
                before == null ? null : before.lastAttemptAt(), before == null ? null : before.lastStatus(),
                before == null ? null : before.lastError(), now, accountId);
        settings.save(saved);
        return view(saved);
    }

    public void delete(UUID accountId, UUID projectId) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        settings.delete(projectId);
    }

    /** Sends an empty batch to the configured collector and reports its answer; the watermark does not move. */
    public TelemetryExporter.Result test(UUID accountId, UUID projectId) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        TelemetrySettings s = settings.find(projectId).orElseThrow(
                () -> OfficiumException.badRequest("telemetry_not_configured", "Telemetry export is off"));
        return exporter.export(projectId, s.endpoint(), s.headers(), List.of());
    }

    private static final View OFF = new View(false, null, List.of(), null, null, null, null);

    private static View view(TelemetrySettings s) {
        return new View(true, s.endpoint(), s.headers().keySet().stream().sorted().toList(), s.exportedUntil(),
                s.lastAttemptAt(), s.lastStatus(), s.lastError());
    }
}
