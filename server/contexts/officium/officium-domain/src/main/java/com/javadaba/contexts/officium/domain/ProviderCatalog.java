package com.javadaba.contexts.officium.domain;

import java.util.List;
import java.util.stream.Collectors;

/** The closed list of providers a run config may name (JAVA-2227): data the board serves, so a new row needs no build. */
@FunctionalInterface
public interface ProviderCatalog {

    List<Provider> all();

    /** The three seeded providers, for callers with no store behind them. */
    static ProviderCatalog seeded() {
        List<Provider> seeded = List.of(
                new Provider(Provider.CLAUDE_CODE, "Claude Code", List.of("low", "medium", "high", "xhigh", "max")),
                new Provider("codex", "Codex", List.of("low", "medium", "high")),
                new Provider("local", "Local model", List.of()));
        return () -> seeded;
    }

    /** {@code 400 invalid_role_matrix} unless the provider is on the list and the effort is one of its own. */
    default void validate(RunConfig run) {
        Provider provider = all().stream().filter(p -> p.id().equals(run.provider())).findFirst()
                .orElseThrow(() -> OfficiumException.badRequest("invalid_role_matrix", "Unknown provider: "
                        + run.provider() + ". One of: " + all().stream().map(Provider::id)
                                .collect(Collectors.joining(", "))));
        String effort = run.effort() == null ? null : run.effort().wire();
        if (provider.efforts().isEmpty()) {
            if (effort != null) {
                throw OfficiumException.badRequest("invalid_role_matrix",
                        "Provider " + provider.id() + " has no effort control; effort must be null, not: " + effort);
            }
        } else if (effort == null) {
            throw OfficiumException.badRequest("invalid_role_matrix", "A model needs its effort");
        } else if (!provider.efforts().contains(effort)) {
            throw OfficiumException.badRequest("invalid_role_matrix", "An effort for " + provider.id()
                    + " is one of " + String.join(", ", provider.efforts()) + ", not: " + effort);
        }
    }
}
