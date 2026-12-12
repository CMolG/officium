package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.ports.RoleCatalog;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.util.Optional;

/**
 * What a phase run is recorded against besides the card (card://JAVA-2193): the role catalog (a role's mods and tool
 * tier), the live agent sessions ({@link AgentWorkBoard}, shared with {@link AgentWorkService}, which cannot be
 * injected into {@code CardService} without a cycle) and the Officium release in force.
 */
@ApplicationScoped
public class RunContext {

    private final RoleCatalog catalog;
    private final AgentWorkBoard board;
    private final String release;

    @Inject
    public RunContext(RoleCatalog catalog, @ConfigProperty(name = "officium.release") Optional<String> release) {
        this(catalog, new AgentWorkBoard(Clock.systemUTC()), release.orElse(null));
    }

    RunContext(RoleCatalog catalog, AgentWorkBoard board, String release) {
        this.catalog = catalog;
        this.board = board;
        this.release = release == null || release.isBlank() ? null : release.strip();
    }

    RoleCatalog catalog() {
        return catalog;
    }

    AgentWorkBoard board() {
        return board;
    }

    /** The release this app-api runs, or null when the deploy did not say. */
    String release() {
        return release;
    }
}
