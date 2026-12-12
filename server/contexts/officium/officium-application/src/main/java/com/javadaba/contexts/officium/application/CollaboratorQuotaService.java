package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.CollaboratorQuota;
import com.javadaba.contexts.officium.domain.Entitlements;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.AccountEntitlements;
import com.javadaba.contexts.officium.domain.ports.CollaboratorRepository;
import com.javadaba.contexts.officium.domain.ports.OrganizationAccounts;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * The collaborators an owner includes across all their projects (JAVA-1009). Counted per owner, so
 * ten projects with four people each are still four people. Only a change that brings a NEW person
 * past the cap is refused: the same person on a second project, a role change and any removal never
 * are, and an owner already over the cap keeps everyone (grandfathered).
 *
 * <p>The cap is {@link #capOf}: an owner with the {@code business-seats} entitlement has none (every
 * person is a seat), an organization without it has 0, and a person keeps {@link #INCLUDED} (JAVA-1010).
 * Every entry point that gives someone access calls {@link #requireRoomFor}: that is the
 * rule, and a new path that skips it lets the cap be passed.
 */
@ApplicationScoped
public class CollaboratorQuotaService {

    /** user decision 2026-10-06: Free and Personal alike; a fifth person means Business. */
    static final int INCLUDED = 3;

    private final CollaboratorRepository collaborators;
    private final AccountEntitlements entitlements;
    private final OrganizationAccounts organizations;
    private final SeatSync seats;

    public CollaboratorQuotaService(CollaboratorRepository collaborators, AccountEntitlements entitlements,
            OrganizationAccounts organizations, SeatSync seats) {
        this.collaborators = collaborators;
        this.entitlements = entitlements;
        this.organizations = organizations;
        this.seats = seats;
    }

    /** Called after any change of who has access to the owner's projects: the paid seats follow (JAVA-1010). */
    public void peopleChanged(UUID ownerAccountId) {
        seats.sync(ownerAccountId);
    }

    /** The owner's cap on people: {@code null} is no cap (Business seats). */
    Integer capOf(UUID ownerAccountId) {
        if (entitlements.of(ownerAccountId).contains(Entitlements.BUSINESS_SEATS)) {
            return null;
        }
        return organizations.isOrganization(ownerAccountId) ? 0 : INCLUDED;
    }

    public CollaboratorQuota quotaOf(UUID ownerAccountId) {
        return new CollaboratorQuota(collaborators.collaboratorsOf(ownerAccountId).size(), capOf(ownerAccountId));
    }

    /**
     * Refuses when the {@code joining} accounts include someone the owner does not count yet and the
     * total would pass the cap. Nothing is written by a refused call: the caller checks first.
     *
     * <p>Concurrent adds can both pass at two of three and end at four: the check reads, then the
     * write follows, with no lock between them. Accepted: this is a product limit, not a security
     * boundary, and the next add re-reads the true count and refuses.
     */
    public void requireRoomFor(UUID ownerAccountId, Collection<UUID> joining) {
        Integer cap = capOf(ownerAccountId);
        if (cap == null) {
            return;
        }
        Set<UUID> current = collaborators.collaboratorsOf(ownerAccountId);
        Set<UUID> added = new LinkedHashSet<>(joining);
        added.remove(ownerAccountId);
        added.removeAll(current);
        if (added.isEmpty() || current.size() + added.size() <= cap) {
            return;
        }
        throw OfficiumException.forbidden("business_plan_required", String.format(Locale.ROOT,
                "Your account includes up to %d collaborators across all your projects, and %d people already "
                        + "have access. More people need the Business plan. To make room now, remove someone.",
                cap, current.size()));
    }
}
