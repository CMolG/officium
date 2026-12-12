package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.QuotaReading;
import com.javadaba.contexts.officium.domain.ports.QuotaReadingRepository;
import com.javadaba.contexts.officium.domain.ports.SessionKindRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * card://JAVA-1845: validates and stores the quota readings a session report carries. Readings are the account's,
 * seen by the session's status line, so a session never owns a share: the report apportions them later.
 * A report with no readings stores none, and says nothing is read.
 */
@ApplicationScoped
public class SessionQuotaRecorder {

    static final int MAX_READINGS = 200;
    static final Set<String> KINDS = Set.of("loop", "interactive");
    private static final Duration SLACK = Duration.ofHours(1);

    private final QuotaReadingRepository readings;
    private final SessionKindRepository kinds;

    @Inject
    public SessionQuotaRecorder(QuotaReadingRepository readings, SessionKindRepository kinds) {
        this.readings = readings;
        this.kinds = kinds;
    }

    /** The kind is loop, interactive or absent: an old client sends none. */
    static String requireKind(String kind) {
        if (kind != null && !KINDS.contains(kind)) {
            throw OfficiumException.badRequest("invalid_usage", "kind is loop or interactive");
        }
        return kind;
    }

    /** Replaces the session's readings, all inside the report's span plus or minus an hour. */
    public void record(UUID accountId, String sessionRef, List<QuotaReading> quota, Instant from, Instant to) {
        List<QuotaReading> given = quota == null ? List.of() : quota;
        if (given.size() > MAX_READINGS) {
            throw OfficiumException.badRequest("invalid_usage", "A report carries at most " + MAX_READINGS
                    + " quota readings");
        }
        for (QuotaReading reading : given) {
            if (reading.at().isBefore(from.minus(SLACK)) || reading.at().isAfter(to.plus(SLACK))) {
                throw OfficiumException.badRequest("invalid_usage",
                        "A quota reading falls outside the session's span");
            }
        }
        readings.replaceForSession(accountId, sessionRef, given);
    }

    /** Marks the session's rows loop or interactive; an old client sends none and marks nothing. */
    public void markKind(String sessionRef, String kind) {
        if (kind != null) {
            kinds.mark(sessionRef, kind);
        }
    }
}
