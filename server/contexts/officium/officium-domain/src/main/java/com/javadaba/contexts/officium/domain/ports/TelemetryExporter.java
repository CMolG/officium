package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.TelemetrySpan;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Sends spans to a project's collector (card://JAVA-2160). */
public interface TelemetryExporter {

    /** The collector's answer: the HTTP status and, on a refusal, the start of its body. */
    record Result(int status, String error) {

        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    /** Refuses an endpoint this server must not call: a non-public address, or http while insecure is off. */
    void vet(String endpoint);

    /** Never throws for a collector's refusal or an unreachable one: that is a {@link Result}. */
    Result export(UUID projectId, String endpoint, Map<String, String> headers, List<TelemetrySpan> spans);
}
