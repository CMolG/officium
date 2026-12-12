package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.CapabilityFilter;
import com.javadaba.contexts.officium.domain.RunConfig;
import com.javadaba.contexts.officium.domain.ToolTier;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog.CapabilityContent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a card's {@code runConfigs} carry beside each role's model and effort: its {@code toolTier} (JAVA-1445) and the
 * {@code capabilities} it may use in that cell (JAVA-1839).
 */
final class RunConfigCapabilities {

    private RunConfigCapabilities() {
    }

    /**
     * Each role's {@code {provider, model, effort}} with its {@code toolTier} beside them. A role the catalog gives no
     * tier to has no {@code toolTier} key: the catalog is the one that says what a role may do.
     */
    static Map<String, Map<String, Object>> withToolTiers(Map<String, RunConfig> byRole,
            Map<String, ToolTier> toolTiers) {
        Map<String, Map<String, Object>> runConfigs = new LinkedHashMap<>();
        byRole.forEach((role, run) -> {
            Map<String, Object> wire = new LinkedHashMap<>(run.toWire());
            ToolTier tier = toolTiers.get(role);
            if (tier != null) {
                wire.put("toolTier", tier.wire());
            }
            runConfigs.put(role, wire);
        });
        return runConfigs;
    }

    /**
     * The same runConfigs with each role's {@code capabilities}. A catalog with no capabilities leaves them as they
     * are, so a project without any sees an unchanged wire. {@code ready} is the reading machine's report, or null.
     */
    static Map<String, Map<String, Object>> withCapabilities(Map<String, Map<String, Object>> runConfigs,
            List<CapabilityContent> catalog, Set<String> ready) {
        if (catalog.isEmpty()) {
            return runConfigs;
        }
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        runConfigs.forEach((role, wire) -> {
            Map<String, Object> cell = new LinkedHashMap<>(wire);
            RunConfig run = new RunConfig((String) wire.get("provider"), (String) wire.get("model"), null);
            ToolTier tier = wire.get("toolTier") instanceof String s ? ToolTier.fromWire(s) : null;
            cell.put("capabilities", CapabilityFilter.allowed(role, run, tier, catalog, ready));
            out.put(role, cell);
        });
        return out;
    }
}
