package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.PhaseRunRepository;
import com.javadaba.contexts.officium.domain.ports.ReviewOutcomeRepository;
import com.javadaba.contexts.officium.domain.ports.RoutingLockfileRepository;
import com.javadaba.contexts.officium.domain.routing.Calibration;
import com.javadaba.contexts.officium.domain.routing.Hysteresis;
import com.javadaba.contexts.officium.domain.routing.LockfileCompiler;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile.Status;
import com.javadaba.contexts.officium.domain.routing.RoutingObservations;
import com.javadaba.contexts.officium.domain.routing.RoutingProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A project's routing profiles (card://JAVA-2608): compiled from the registry and the cells, calibrated by the
 * project's own runs (each run into Review and its first review decision), kept as immutable SemVer lockfiles, and
 * moved through candidate, canary, active and archived by the owner. Activating one archives the one it replaces, so
 * a profile has one active lockfile at a time; a lockfile that routes to a provisional model stays a candidate.
 */
@ApplicationScoped
public class RoutingService {

    private final RoutingCatalog catalog;
    private final RoutingLockfileRepository lockfiles;
    private final PhaseRunRepository runs;
    private final ReviewOutcomeRepository outcomes;
    private final ProjectAccessGuard guard;
    private final Clock clock;

    @Inject
    public RoutingService(RoutingCatalog catalog, RoutingLockfileRepository lockfiles, PhaseRunRepository runs,
            ReviewOutcomeRepository outcomes, ProjectAccessGuard guard) {
        this(catalog, lockfiles, runs, outcomes, guard, Clock.systemUTC());
    }

    RoutingService(RoutingCatalog catalog, RoutingLockfileRepository lockfiles, PhaseRunRepository runs,
            ReviewOutcomeRepository outcomes, ProjectAccessGuard guard, Clock clock) {
        this.catalog = catalog;
        this.lockfiles = lockfiles;
        this.runs = runs;
        this.outcomes = outcomes;
        this.guard = guard;
        this.clock = clock;
    }

    /** What a compile produced, and whether it was stored (nothing is when nothing changed, or on a dry run). */
    public record CompileView(RoutingLockfile lockfile, String change, boolean stored, int calibratedCells) {
    }

    /**
     * Compiles {@code profile} for the project. {@code save}: store it as a new candidate when it differs from the
     * newest lockfile of the profile (owner only); otherwise a dry run anyone who can read the project may ask for.
     */
    public CompileView compile(UUID accountId, UUID projectId, RoutingProfile profile, boolean save) {
        if (save) {
            guard.requireAtLeast(projectId, accountId, Role.OWNER);
        } else {
            guard.requireAccess(projectId, accountId);
        }
        Calibration calibration = RoutingObservations.calibrate(runs.listByProject(projectId),
                outcomes.listByProject(projectId), Calibration.DEFAULT_PRIOR_STRENGTH);
        List<RoutingLockfileRepository.Stored> history = lockfiles.list(projectId, profile);
        Optional<RoutingLockfileRepository.Stored> parent = history.stream().findFirst();
        RoutingLockfile anchor = profile == RoutingProfile.QUALITY ? null : current(projectId, RoutingProfile.QUALITY);
        LockfileCompiler.Compiled compiled = LockfileCompiler.compile(profile, catalog.cells(), catalog.models(),
                calibration, parent.map(RoutingLockfileRepository.Stored::lockfile).orElse(null), anchor,
                parent.map(RoutingLockfileRepository.Stored::states).orElse(Map.of()), Hysteresis.DEFAULT);
        boolean changed = parent.isEmpty() || compiled.change() != RoutingLockfile.Change.NONE;
        boolean stored = save && changed && lockfiles.insert(projectId,
                new RoutingLockfileRepository.Stored(compiled.lockfile(), compiled.states(), clock.instant()));
        return new CompileView(compiled.lockfile(), compiled.change().name().toLowerCase(java.util.Locale.ROOT), stored,
                calibration.observations().size());
    }

    /** The project's lockfiles of {@code profile}, newest first. */
    public List<RoutingLockfile> list(UUID accountId, UUID projectId, RoutingProfile profile) {
        guard.requireAccess(projectId, accountId);
        return lockfiles.list(projectId, profile).stream().map(RoutingLockfileRepository.Stored::lockfile).toList();
    }

    /**
     * Moves {@code profile@version} to {@code to} along its lifecycle (owner only). Activating archives the active one
     * first. Refused when the lifecycle does not allow the move, the lockfile cannot leave candidate, or another hand
     * moved it since it was read.
     */
    public RoutingLockfile move(UUID accountId, UUID projectId, RoutingProfile profile, RoutingLockfile.SemVer version,
            Status to) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        RoutingLockfile lock = lockfiles.list(projectId, profile).stream()
                .map(RoutingLockfileRepository.Stored::lockfile)
                .filter(l -> l.version().equals(version)).findFirst()
                .orElseThrow(() -> OfficiumException.notFound("lockfile_not_found", "No such lockfile"));
        RoutingLockfile moved;
        try {
            moved = lock.moveTo(to);
        } catch (IllegalStateException refused) {
            throw OfficiumException.conflict("lockfile_transition", refused.getMessage());
        }
        if (to == Status.ACTIVE) {
            // card://JAVA-2609: a project runs one routing profile at a time, so any active lockfile is archived.
            for (RoutingProfile any : RoutingProfile.values()) {
                RoutingLockfile active = current(projectId, any);
                if (active != null && active.status() == Status.ACTIVE) {
                    lockfiles.moveStatus(projectId, any, active.version(), Status.ACTIVE, Status.ARCHIVED);
                }
            }
        }
        if (!lockfiles.moveStatus(projectId, profile, version, lock.status(), to)) {
            throw OfficiumException.conflict("lockfile_moved", "The lockfile moved since it was read: read it again");
        }
        return moved;
    }

    /** The project's one active lockfile, whatever its profile (card://JAVA-2609). */
    public Optional<RoutingLockfile> active(UUID projectId) {
        return java.util.Arrays.stream(RoutingProfile.values())
                .flatMap(p -> lockfiles.list(projectId, p).stream().map(RoutingLockfileRepository.Stored::lockfile))
                .filter(l -> l.status() == Status.ACTIVE).findFirst();
    }

    /**
     * The model a run of {@code role} with {@code mods} takes under the project's active lockfile: the most specific
     * cell the catalog has (a mod's own, else the role's default) and its primary. Empty without an active lockfile or
     * a routed cell, so the matrix's run stands.
     */
    public Optional<Routed> routeFor(UUID projectId, String role, List<String> mods) {
        return role == null ? Optional.empty() : active(projectId).flatMap(lock -> routeIn(lock, role, mods));
    }

    /**
     * The same under {@code lock}, already read: what a view routes each of its roles with (card://JAVA-2634), so a
     * card read once reads the lockfile once.
     */
    Optional<Routed> routeIn(RoutingLockfile lock, String role, List<String> mods) {
        if (role == null) {
            return Optional.empty();
        }
        Optional<String> key = mods.stream().map(m -> role + "::" + m).filter(lock.cells()::containsKey)
                .findFirst().or(() -> Optional.of(role + "::*").filter(lock.cells()::containsKey));
        return key.flatMap(k -> Optional.ofNullable(lock.cells().get(k)).filter(c -> !c.blocked())
                .map(cell -> new Routed(lock.ref(), lock.matrixHash(), cell.primary(), cell.fallbacks(),
                        catalog.models().stream().filter(m -> m.id().equals(cell.primary())).findFirst()
                                .map(com.javadaba.contexts.officium.domain.routing.ModelProfile::provider).orElse(null),
                        k)));
    }

    /** A routed run: the lockfile it came from, its cell, the model and its fallbacks (the trace fields). */
    public record Routed(String profileVersion, String matrixHash, String model, List<String> fallbacks,
            String provider, String cell) {
    }

    /** This machine's overrides of the project's active lockfile, for {@code inventory} (card://JAVA-2609). */
    public Optional<com.javadaba.contexts.officium.domain.routing.OverrideResolver.Overrides> overrides(
            UUID accountId, UUID projectId, com.javadaba.contexts.officium.domain.routing.LocalInventory inventory) {
        guard.requireAccess(projectId, accountId);
        return active(projectId).map(lock -> com.javadaba.contexts.officium.domain.routing.OverrideResolver.resolve(
                lock, catalog.cells(), catalog.models(), inventory));
    }

    /** The active lockfile of a profile, else its newest one, else null. */
    RoutingLockfile current(UUID projectId, RoutingProfile profile) {
        List<RoutingLockfile> list = lockfiles.list(projectId, profile).stream()
                .map(RoutingLockfileRepository.Stored::lockfile).toList();
        return list.stream().filter(l -> l.status() == Status.ACTIVE).findFirst()
                .orElse(list.stream().findFirst().orElse(null));
    }
}
