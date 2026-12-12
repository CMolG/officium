package com.javadaba.contexts.officium.infrastructure.adapters.outbound.telemetry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.TelemetrySettings;
import com.javadaba.contexts.officium.domain.TelemetrySpan;
import com.javadaba.contexts.officium.domain.ports.TelemetryExporter;
import com.javadaba.platform.http.BlockedTargetException;
import com.javadaba.platform.http.GuardedHttp;
import com.javadaba.platform.http.PublicUrlGuard;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Posts a project's spans to its OTLP/HTTP collector (card://JAVA-2160). The URL goes through the platform guard on
 * every send and no redirect is followed. A refusal or an unreachable collector is a {@link Result}, never a throw,
 * and its body is cut to {@value TelemetrySettings#MAX_ERROR_LENGTH} characters.
 */
@ApplicationScoped
public class HttpOtlpTraceExporter implements TelemetryExporter {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final PublicUrlGuard guard;
    private final GuardedHttp http;
    private final OtlpJsonEncoder encoder;
    private final boolean allowInsecure;

    HttpOtlpTraceExporter(PublicUrlGuard guard, ObjectMapper mapper,
            @ConfigProperty(name = "officium.telemetry.allow-insecure", defaultValue = "false") boolean allowInsecure) {
        this.guard = guard;
        this.http = new GuardedHttp(guard, TIMEOUT, false);
        this.encoder = new OtlpJsonEncoder(mapper);
        this.allowInsecure = allowInsecure;
    }

    @Override
    public void vet(String endpoint) {
        try {
            URI uri = guard.check(endpoint);
            if (!allowInsecure && !"https".equals(uri.getScheme().toLowerCase(Locale.ROOT))) {
                throw refused("The collector endpoint must be https");
            }
        } catch (BlockedTargetException ex) {
            throw refused("The collector endpoint is not a public http(s) address");
        }
    }

    @Override
    public Result export(UUID projectId, String endpoint, Map<String, String> headers, List<TelemetrySpan> spans) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(guard.check(endpoint)).timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(encoder.encode(projectId, spans)));
            headers.forEach(request::header);
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
            return new Result(response.statusCode(), ok ? null : cut(response.body()));
        } catch (BlockedTargetException ex) {
            return new Result(0, "The collector endpoint is not a public address");
        } catch (IOException ex) {
            return new Result(0, "The collector could not be reached");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new Result(0, "The export was interrupted");
        }
    }

    private static String cut(String body) {
        String text = body == null ? "" : body.strip();
        return text.length() <= TelemetrySettings.MAX_ERROR_LENGTH
                ? text
                : text.substring(0, TelemetrySettings.MAX_ERROR_LENGTH);
    }

    private static OfficiumException refused(String message) {
        return OfficiumException.badRequest("telemetry_endpoint_refused", message);
    }
}
