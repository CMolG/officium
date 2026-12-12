package com.javadaba.contexts.officium.domain.ports;

import java.util.UUID;

/**
 * The seats an organization pays for (JAVA-1010), answered by billing. Officium says how many people have access;
 * it never sees a subscription or a price. Setting is absolute and idempotent, and does nothing for an organization
 * without a Business subscription.
 */
public interface SeatBilling {

    void setSeats(UUID organizationId, long seats);
}
