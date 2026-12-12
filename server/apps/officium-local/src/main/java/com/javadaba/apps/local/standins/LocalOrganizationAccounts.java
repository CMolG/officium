package com.javadaba.apps.local.standins;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.OrganizationAccounts;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Set;
import java.util.UUID;

/**
 * Officium Local has no organizations: every account is a person, as for a Cloud user with no organization.
 * Reads answer none, so access stays owner- and member-based; making or changing an organization fails
 * loudly (its resource is not in the edition either), never as a silent success.
 */
@ApplicationScoped
public class LocalOrganizationAccounts implements OrganizationAccounts {

    private static OfficiumException unavailable() {
        return new OfficiumException("organizations_unavailable", "Organizations are not part of Officium Local", 404);
    }

    @Override
    public UUID create(String name, UUID creator) {
        throw unavailable();
    }

    @Override
    public boolean isOrganization(UUID accountId) {
        return false;
    }

    @Override
    public Set<UUID> adminsOf(UUID organizationId) {
        return Set.of();
    }

    @Override
    public boolean isAdmin(UUID organizationId, UUID accountId) {
        return false;
    }

    @Override
    public void addAdmin(UUID organizationId, UUID accountId, UUID addedBy) {
        throw unavailable();
    }

    @Override
    public void removeAdmin(UUID organizationId, UUID accountId) {
        throw unavailable();
    }

    @Override
    public Set<UUID> administeredBy(UUID accountId) {
        return Set.of();
    }
}
