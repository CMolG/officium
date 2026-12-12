package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.QuotaReading;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The account's quota readings (card://JAVA-1845). */
public interface QuotaReadingRepository {

    /** Replaces what an earlier report of the same session wrote; a null session is the account sampler's. */
    void replaceForSession(UUID accountId, String sessionRef, List<QuotaReading> readings);

    /** The account's readings with {@code at} inside {@code [from, to)}, oldest first. */
    List<QuotaReading> listByAccountAndRange(UUID accountId, Instant from, Instant to);
}
