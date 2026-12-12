package com.javadaba.contexts.officium.domain.ports;

import java.util.Set;
import java.util.UUID;

/**
 * The organizations that own projects (JAVA-1010). An organization is an account of its own with no login:
 * its administrators are people, and every per-owner seam (teams, folders, quota, billing) keys on its account
 * id exactly as it keys on a person's.
 */
public interface OrganizationAccounts {

    /** Makes the organization account and its Officium row, with {@code creator} as its first administrator. */
    UUID create(String name, UUID creator);

    boolean isOrganization(UUID accountId);

    Set<UUID> adminsOf(UUID organizationId);

    boolean isAdmin(UUID organizationId, UUID accountId);

    /** Idempotent: adding an administrator who already is one changes nothing. */
    void addAdmin(UUID organizationId, UUID accountId, UUID addedBy);

    /** Removes an administrator; the last one is never removed, which is the caller's rule to check first. */
    void removeAdmin(UUID organizationId, UUID accountId);

    /** The organizations the account administers. */
    Set<UUID> administeredBy(UUID accountId);
}
