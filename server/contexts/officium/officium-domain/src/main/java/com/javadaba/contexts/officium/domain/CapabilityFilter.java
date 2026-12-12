package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.ports.RoleCatalog.CapabilityContent;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The capabilities a role may use for one card and phase (JAVA-1839): those of the catalog whose role, provider, model
 * and tool tier match the cell, and that the reading machine reported ready. {@code surfaces} and {@code os} are not
 * checked here: the server cannot see the client's version or system, and readiness proves them.
 */
public final class CapabilityFilter {

    /** Providers a manifest names, by the run-config provider that satisfies them. */
    private static final Map<String, Set<String>> SATISFIES = Map.of(
            Provider.CLAUDE_CODE, Set.of("anthropic-subscription", "anthropic-api", Provider.CLAUDE_CODE));

    private CapabilityFilter() {
    }

    /**
     * @param ready the ids the machine reported ready; {@code null} when it never reported, which filters nothing
     * @return the allowed capability ids, sorted
     */
    public static List<String> allowed(String role, RunConfig cell, ToolTier cellTier,
            List<CapabilityContent> catalog, Set<String> ready) {
        return catalog.stream()
                .filter(c -> strings(c.spec(), "roles").contains(role))
                .filter(c -> providerMatches(cell.provider(), strings(c.spec(), "providers")))
                .filter(c -> !strings(c.spec(), "unavailableOn").contains(cell.provider()))
                .filter(c -> modelMatches(cell, strings(c.spec(), "models")))
                .filter(c -> tierFits(c.spec(), cellTier))
                .filter(c -> ready == null || ready.contains(c.key()))
                .map(CapabilityContent::key)
                .sorted()
                .toList();
    }

    private static boolean providerMatches(String cellProvider, List<String> wanted) {
        Set<String> satisfied = SATISFIES.getOrDefault(cellProvider, Set.of(cellProvider));
        return wanted.stream().anyMatch(satisfied::contains);
    }

    private static boolean modelMatches(RunConfig cell, List<String> models) {
        if (models.isEmpty()) {
            return true;
        }
        return models.stream().anyMatch(entry -> {
            int slash = entry.indexOf('/');
            String provider = slash < 0 ? null : entry.substring(0, slash);
            String model = slash < 0 ? entry : entry.substring(slash + 1);
            return model.equals(cell.model())
                    && (provider == null || providerMatches(cell.provider(), List.of(provider)));
        });
    }

    private static boolean tierFits(Map<String, Object> spec, ToolTier cellTier) {
        Object tier = spec.get("toolTier");
        return tier == null || cellTier == null || ToolTier.fromWire(tier.toString()).compareTo(cellTier) <= 0;
    }

    private static List<String> strings(Map<String, Object> spec, String key) {
        return spec.get(key) instanceof List<?> list ? list.stream().map(Object::toString).toList() : List.of();
    }
}
