package com.javadaba.contexts.officium.domain.routing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * What one machine can run (card://JAVA-2609): the providers it has credentials or a launcher for (by name, never a
 * key's value), and its local models with the speed measured on its own hardware. A local model costs nothing per
 * token. Its {@link #hash()} keys the overrides cache with the lockfile's matrix hash: the overrides are computed
 * again only when either changes.
 */
public record LocalInventory(Set<String> providers, List<LocalModel> local) {

    /**
     * A model served on this machine (Ollama, LM Studio, vLLM): its quality priors come from the registry entry it
     * names ({@code like}), else from what it reports; its speed is measured here.
     */
    public record LocalModel(String id, String runtime, double qCode, double qTool, double qReason, double ttftMs,
            double tps, ModelProfile.Capabilities capabilities) {
    }

    public LocalInventory {
        providers = Set.copyOf(new TreeSet<>(providers));
        local = List.copyOf(local);
    }

    /** The registry models whose provider this machine has, and its local models as free models. */
    public List<ModelProfile> models(Collection<ModelProfile> registry) {
        List<ModelProfile> out = new ArrayList<>(
                registry.stream().filter(m -> providers.contains(m.provider())).toList());
        for (LocalModel m : local) {
            out.add(new ModelProfile(m.id(), "local", m.qCode(), m.qTool(), m.qReason(), m.ttftMs(), m.tps(), 0, 0, 0,
                    m.capabilities(), true));
        }
        return out;
    }

    /** A stable hash of the inventory: providers, and each local model with its measured speed rounded. */
    public String hash() {
        StringBuilder text = new StringBuilder(String.join(",", new TreeSet<>(providers)));
        local.stream().sorted(java.util.Comparator.comparing(LocalModel::id)).forEach(m -> text.append('|')
                .append(m.id()).append('@').append(m.runtime()).append(':').append(Math.round(m.tps()))
                .append('/').append(Math.round(m.ttftMs() / 50) * 50));
        return "sha256:" + LockfileCompiler.sha256(text.toString());
    }
}
