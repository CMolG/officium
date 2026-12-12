package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Effort;
import com.javadaba.contexts.officium.domain.ProviderCatalog;
import com.javadaba.contexts.officium.domain.ReviewSeverity;
import com.javadaba.contexts.officium.domain.RunConfig;
import com.javadaba.contexts.officium.domain.WorkProfiles;
import com.javadaba.contexts.officium.domain.routing.RoutingLockfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The run a card or a sweep is served with, after its matrix cell and the shuffle draw (card://JAVA-2634): under the
 * project's active routing lockfile each role takes its cell's primary model (card://JAVA-2609), and a run sent back
 * twice or more goes one effort step up (card://JAVA-2614). Every card and sweep view is served through here, and
 * next-run reads its run from those views, so a session started on its unit's run reads that same run on the card.
 * On 2026-11-25 next-run alone applied both, and 44% of the loop's sessions only relaunched onto the card's run.
 *
 * <p>A routed model the project's active profile forbids (Eco builds on Sonnet only, JAVA-1884) never replaces a
 * matrix run the profile allows (card://JAVA-2655: the lockfile put sweeps on Haiku, 84% of them delivered nothing).
 *
 * <p>{@code lock} is read once, when the view is built; null is a project with no active lockfile. The escalation
 * stops at the top of {@code providers}' efforts for the run's provider: Codex tops at {@code high}, and a step past
 * it is no effort its CLI takes (card://JAVA-2759).
 */
public record RunRouting(RoutingService routing, RoutingLockfile lock, ProviderCatalog providers, String profileId) {

    /** No lockfile: the matrix's run, escalated after its send-backs. */
    public static final RunRouting NONE = new RunRouting(null, null, ProviderCatalog.seeded(), null);

    /** The routed run of {@code role} with {@code mods}, empty when the lockfile routes none. */
    public Optional<RoutingService.Routed> route(String role, List<String> mods) {
        return routing == null || lock == null
                ? Optional.empty()
                : routing.routeIn(lock, role, mods == null ? List.of() : mods);
    }

    /** {@code run} of {@code role} as served: its routed model, then its effort escalated after {@code returns}. */
    public RunConfig serve(String role, List<String> mods, RunConfig run, int returns) {
        if (run == null) {
            return null;
        }
        RunConfig routed = route(role, mods, run.model())
                .map(r -> new RunConfig(r.provider() == null ? run.provider() : r.provider(), r.model(), run.effort()))
                .orElse(run);
        String effort = routed.effort() == null ? null : routed.effort().wire();
        String escalated = ReviewSeverity.escalated(effort, returns);
        return escalated == null || escalated.equals(effort) || !takes(routed.provider(), escalated)
                ? routed
                : new RunConfig(routed.provider(), routed.model(), Effort.fromWire(escalated));
    }

    /** {@link #route(String, List)} unless it would swap {@code model}, which the profile allows, for one it forbids. */
    public Optional<RoutingService.Routed> route(String role, List<String> mods, String model) {
        return route(role, mods)
                .filter(r -> !WorkProfiles.allows(profileId, model) || WorkProfiles.allows(profileId, r.model()));
    }

    /** Whether {@code provider} lists {@code effort}; a provider the catalog does not know keeps its run's effort. */
    private boolean takes(String provider, String effort) {
        return providers.all().stream().anyMatch(p -> p.id().equals(provider) && p.efforts().contains(effort));
    }

    /** Each role's run through {@link #serve}, with that role's mods. */
    public Map<String, RunConfig> serveAll(Map<String, RunConfig> byRole, Map<String, List<String>> mods,
            int returns) {
        Map<String, RunConfig> served = new LinkedHashMap<>();
        byRole.forEach((role, run) -> served.put(role, serve(role, mods.get(role), run, returns)));
        return served;
    }

    /**
     * The card's own run as served: routed as the role it is for, the eligible role whose cell it is (else the first
     * eligible), the way next-run names the role (card://JAVA-2601).
     */
    public RunConfig serveTop(List<String> eligible, Map<String, RunConfig> byRole, RunConfig run,
            Map<String, List<String>> mods, int returns) {
        String role = eligible.stream().filter(r -> run != null && run.equals(byRole.get(r))).findFirst()
                .orElse(eligible.isEmpty() ? null : eligible.getFirst());
        return serve(role, role == null ? List.of() : mods.get(role), run, returns);
    }
}
