package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ImportFit;
import com.javadaba.contexts.officium.domain.MatrixOption;
import com.javadaba.contexts.officium.domain.MatrixOptionKind;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.contexts.officium.domain.PhaseFit;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.ports.MatrixOptionRepository;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Importing a market item into a project's matrix as an option (card://JAVA-1925). Officium owns the permission: the
 * owner who may edit the matrix. An import never changes a cell's current role; it adds an option the matrix page may
 * pick for the phase.
 */
@ApplicationScoped
public class MatrixOptionService {

    /** How an import ended: {@code imported} or {@code already}. */
    public record Result(String status, MatrixOption option) {
    }

    /** {@code 409 newer_present}: the project holds a newer version, and {@code current} is that option. */
    public static class NewerPresentException extends OfficiumException implements VersionConflict {

        private final MatrixOption current;

        NewerPresentException(MatrixOption current) {
            super("newer_present", "A newer version is in this project: " + current.version(), 409);
            this.current = current;
        }

        @Override
        public Object current() {
            return current;
        }
    }

    private final MatrixOptionRepository options;
    private final ProjectAccessGuard guard;
    private final RoleCatalog catalog;
    private final ActivityPublisher activity;
    private final Clock clock;

    @Inject
    public MatrixOptionService(MatrixOptionRepository options, ProjectAccessGuard guard, RoleCatalog catalog,
            ActivityPublisher activity) {
        this(options, guard, catalog, activity, Clock.systemUTC());
    }

    MatrixOptionService(MatrixOptionRepository options, ProjectAccessGuard guard, RoleCatalog catalog,
            ActivityPublisher activity, Clock clock) {
        this.options = options;
        this.guard = guard;
        this.catalog = catalog;
        this.activity = activity;
        this.clock = clock;
    }

    /** The options a project holds, for the matrix page; any reader of the project may ask. */
    public List<MatrixOption> list(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        return options.list(projectId);
    }

    /** Each phase with whether the item fits it and why: the one rule the dialog and {@link #importOption} share. */
    public List<PhaseFit> fit(UUID accountId, UUID projectId, MatrixOptionKind kind, String key) {
        guard.requireAccess(projectId, accountId);
        return ImportFit.of(kind, declaredPhases(kind, key));
    }

    public Result importOption(UUID accountId, UUID projectId, MatrixOptionKind kind, String key, Phase phase,
            boolean replace, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.OWNER);
        int version = version(kind, key);
        PhaseFit fit = ImportFit.of(kind, declaredPhases(kind, key)).stream().filter(f -> f.phase() == phase)
                .findFirst().orElseThrow();
        if (!fit.fits()) {
            throw new OfficiumException("not_a_match", fit.why(), 422);
        }
        Optional<MatrixOption> present = options.find(projectId, kind, key, phase);
        if (present.isPresent() && present.get().version() == version) {
            return new Result("already", present.get());
        }
        if (present.isPresent() && present.get().version() > version && !replace) {
            throw new NewerPresentException(present.get());
        }
        Instant now = Instant.now(clock);
        MatrixOption option = new MatrixOption(kind, key, version, phase, accountId, now);
        options.save(projectId, option);
        activity.record(projectId, null, null, actor, "project.matrixOption",
                "Imported " + kind.wire() + " " + key + " for " + phase.wire(), now);
        return new Result("imported", option);
    }

    private int version(MatrixOptionKind kind, String key) {
        return switch (kind) {
            case ROLE -> catalog.find(key).map(RoleCatalog.RoleContent::version).orElseThrow(() -> unknown(kind, key));
            case MOD -> catalog.findMod(key).map(RoleCatalog.ModContent::version).orElseThrow(() -> unknown(kind, key));
            case STEP -> 1;
        };
    }

    private Set<Phase> declaredPhases(MatrixOptionKind kind, String key) {
        return switch (kind) {
            case STEP -> EnumSet.of(Phase.ACTION);
            case ROLE -> phasesOf(catalog.find(key).orElseThrow(() -> unknown(kind, key)).tags());
            case MOD -> {
                RoleCatalog.ModContent mod = catalog.findMod(key).orElseThrow(() -> unknown(kind, key));
                Set<Phase> phases = EnumSet.noneOf(Phase.class);
                mod.requiredBy().forEach(roleId -> catalog.find(roleId)
                        .ifPresent(role -> phases.addAll(phasesOf(role.tags()))));
                yield phases;
            }
        };
    }

    /** A role's phases are its {@code phase-*} tags, never the wording of its title. */
    private static Set<Phase> phasesOf(List<String> tags) {
        Set<Phase> phases = EnumSet.noneOf(Phase.class);
        for (String tag : tags) {
            for (Phase phase : Phase.values()) {
                if (tag.equals("phase-" + phase.wire())) {
                    phases.add(phase);
                }
            }
        }
        return phases;
    }

    private static OfficiumException unknown(MatrixOptionKind kind, String key) {
        return OfficiumException.notFound("item_not_found", "No " + kind.wire() + " " + key + " in the catalog");
    }
}
