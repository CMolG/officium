package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.ports.CollaboratorRepository;
import com.javadaba.contexts.officium.domain.ports.OrganizationAccounts;
import com.javadaba.contexts.officium.domain.ports.SeatBilling;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Keeps an organization's paid seats equal to its people (JAVA-1010): the administrators plus everyone with access
 * to its projects, at least one. An access change commits first and this runs after it: a failed call is logged,
 * never thrown, and the hourly reconciler repairs it, so Stripe being down never blocks someone's access.
 */
@ApplicationScoped
public class SeatSync {

    private static final Logger LOG = Logger.getLogger(SeatSync.class.getName());

    private final CollaboratorRepository collaborators;
    private final OrganizationAccounts organizations;
    private final SeatBilling billing;

    public SeatSync(CollaboratorRepository collaborators, OrganizationAccounts organizations, SeatBilling billing) {
        this.collaborators = collaborators;
        this.organizations = organizations;
        this.billing = billing;
    }

    /** The seats of an organization. */
    public long seatsOf(UUID organizationId) {
        Set<UUID> people = new HashSet<>(organizations.adminsOf(organizationId));
        people.addAll(collaborators.collaboratorsOf(organizationId));
        return Math.max(1, people.size());
    }

    /** Syncs {@code owner}'s seats when it is an organization; a person owner has none. */
    public void sync(UUID owner) {
        if (!organizations.isOrganization(owner)) {
            return;
        }
        long seats = seatsOf(owner);
        try {
            billing.setSeats(owner, seats);
        } catch (RuntimeException failure) {
            LOG.log(Level.WARNING, "officium.seats.sync_failed organization=" + owner + " seats=" + seats, failure);
        }
    }
}
