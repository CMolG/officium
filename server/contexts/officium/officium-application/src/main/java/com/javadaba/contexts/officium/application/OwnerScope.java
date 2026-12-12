package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.OrganizationAccounts;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/**
 * Whose account an owner-scoped call acts for (JAVA-1010): the caller's own, or, when {@code organizationId}
 * is sent, that organization's, provided the caller administers it. Anyone else gets 404, so an organization
 * is never confirmed to a stranger. Every service already keys on the owner account, so resolving the scope
 * once at the edge is the whole change.
 */
@ApplicationScoped
public class OwnerScope {

    private final OrganizationAccounts organizations;

    public OwnerScope(OrganizationAccounts organizations) {
        this.organizations = organizations;
    }

    public UUID resolve(UUID caller, UUID organizationId) {
        if (organizationId == null || organizationId.equals(caller)) {
            return caller;
        }
        if (!organizations.isAdmin(organizationId, caller)) {
            throw OfficiumException.notFound("organization_not_found", "No such organization");
        }
        return organizationId;
    }
}
