package com.javadaba.apps.local.standins;

import com.javadaba.contexts.officium.domain.ports.SeatBilling;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/** Officium Local has no paid seats: there is no subscription to tell, so setting seats does nothing. */
@ApplicationScoped
public class LocalSeatBilling implements SeatBilling {

    @Override
    public void setSeats(UUID organizationId, long seats) {
        // No subscription to bill.
    }
}
