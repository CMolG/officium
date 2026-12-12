package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.UnitLease;
import com.javadaba.contexts.officium.domain.ports.UnitLeaseRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Which machine holds which unit of work (card://JAVA-2188). The autoloop's claim was a directory in one machine's git
 * dir, so a second machine's pick could not see it; the lease is held here, where every machine's pick passes, and
 * lapses by itself when the machine stops beating, so a crashed slot never strands a unit for good.
 */
@ApplicationScoped
public class UnitLeaseService {

    static final Duration TTL = Duration.ofMinutes(15);

    private final UnitLeaseRepository leases;
    private final Clock clock;

    @Inject
    public UnitLeaseService(UnitLeaseRepository leases) {
        this(leases, Clock.systemUTC());
    }

    UnitLeaseService(UnitLeaseRepository leases, Clock clock) {
        this.leases = leases;
        this.clock = clock;
    }

    /** True when {@code machine} holds the unit after the call: free, lapsed or already its own. */
    public boolean acquire(UUID projectId, String unit, String machine) {
        Instant now = clock.instant();
        return leases.acquire(projectId, unit, normal(machine), now, now.plus(TTL));
    }

    /**
     * What the machine's heartbeat does: every lease it holds lives another {@link #TTL}. A beat names no project, so
     * it renews across them, like the beat's own renewal of the machine's cards.
     */
    public int renew(String machine) {
        Instant now = clock.instant();
        return leases.renew(normal(machine), now, now.plus(TTL));
    }

    public void release(UUID projectId, String unit, String machine) {
        leases.release(projectId, unit, normal(machine));
    }

    /** The live lease on the unit, whoever holds it. */
    public Optional<UnitLease> holder(UUID projectId, String unit) {
        return leases.live(projectId, clock.instant()).stream().filter(lease -> lease.unit().equals(unit)).findFirst();
    }

    /** The units a machine other than {@code machine} holds right now: the ones this machine's pick must pass. */
    public List<String> heldByOthers(UUID projectId, String machine) {
        String mine = normal(machine);
        return leases.live(projectId, clock.instant()).stream().filter(lease -> !lease.machine().equals(mine))
                .map(UnitLease::unit).toList();
    }

    /** Whether {@code machine} holds a live lease on any unit of the project (card://JAVA-2602's project inference). */
    public boolean holdsAny(UUID projectId, String machine) {
        String mine = normal(machine);
        return leases.live(projectId, clock.instant()).stream().anyMatch(lease -> lease.machine().equals(mine));
    }

    static String normal(String machine) {
        return machine.strip().toLowerCase(java.util.Locale.ROOT);
    }
}
