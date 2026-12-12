package com.javadaba.contexts.officium.domain.ports;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** The monthly price of an account's AI subscription, one per provider (cards JAVA-1047, JAVA-2230): none by default. */
public interface AccountSubscriptionRepository {

    /** The account's prices by provider id; a provider without a price is absent from the map. */
    Map<String, Double> monthlyUsdOf(UUID accountId);

    void save(UUID accountId, String provider, double monthlyUsd, Instant updatedAt);
}
