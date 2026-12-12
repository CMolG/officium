package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.AccountDirectory;
import com.javadaba.contexts.officium.domain.ports.OrganizationAccounts;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/**
 * Creating an organization and changing who administers it (JAVA-1010). Only a person makes an organization, and
 * only an administrator changes its administrators; the last one stays. Each administrator is a paid seat, so the
 * seats are synced after every change.
 */
@ApplicationScoped
public class OrganizationRegistry {

    static final int NAME_MAX = 80;

    private final OrganizationAccounts organizations;
    private final AccountDirectory directory;
    private final SeatSync seats;

    public OrganizationRegistry(OrganizationAccounts organizations, AccountDirectory directory, SeatSync seats) {
        this.organizations = organizations;
        this.directory = directory;
        this.seats = seats;
    }

    /** Makes an organization with {@code caller} as its first administrator. */
    public UUID create(UUID caller, String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > NAME_MAX) {
            throw OfficiumException.badRequest("invalid_organization_name",
                    "Give the organization a name of up to " + NAME_MAX + " characters");
        }
        if (organizations.isOrganization(caller)) {
            throw OfficiumException.forbidden("organization_cannot_create", "An organization cannot create one");
        }
        return organizations.create(trimmed, caller);
    }

    public void addAdmin(UUID caller, UUID organizationId, String email) {
        requireAdmin(caller, organizationId);
        AccountDirectory.Found found = ProjectMembershipService.resolveUnambiguousAccount(directory, email);
        organizations.addAdmin(organizationId, found.accountId(), caller);
        seats.sync(organizationId);
    }

    public void removeAdmin(UUID caller, UUID organizationId, UUID adminAccountId) {
        requireAdmin(caller, organizationId);
        if (!organizations.isAdmin(organizationId, adminAccountId)) {
            throw OfficiumException.notFound("administrator_not_found", "No such administrator");
        }
        if (organizations.adminsOf(organizationId).size() == 1) {
            throw OfficiumException.conflict("last_administrator", "An organization keeps at least one administrator");
        }
        organizations.removeAdmin(organizationId, adminAccountId);
        seats.sync(organizationId);
    }

    private void requireAdmin(UUID caller, UUID organizationId) {
        if (!organizations.isAdmin(organizationId, caller)) {
            throw OfficiumException.notFound("organization_not_found", "No such organization");
        }
    }
}
