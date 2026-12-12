package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The mods a work profile mounts on a card's cells (card://JAVA-1569): which Fluxor mods, by their kebab-case id,
 * every role that works the cell follows besides the ones its own sheet requires. Rows are the role matrix's row
 * keys (a category, or the spike's ux-ui subtype) and the {@link Signal} wire values, so a signal mounts its mods
 * on any card that carries it. A mod here is only an id, like a role: whether it exists is Fluxor's to say.
 *
 * <p>{@code excluded} (card://JAVA-2611) is each phase's mods no role, signal, workflow or cell may mount: applied
 * last ({@link #without}), so an excluded mod never comes back. On the wire it is the reserved row
 * {@value #EXCLUDED_ROW}; an overlay keeps the union of both sides (the work profile's and the project's).
 */
public record ModMatrix(Map<String, Map<Phase, List<String>>> cells, Map<Phase, Set<String>> excluded) {

    /** The wire row that carries {@link #excluded}, beside the category and signal rows. */
    public static final String EXCLUDED_ROW = "excluded";
    static final Pattern MOD_ID = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int MAX_MOD_ID = 64;
    static final int MAX_MODS_PER_CELL = 20;

    public ModMatrix(Map<String, Map<Phase, List<String>>> cells) {
        this(cells, Map.of());
    }

    public ModMatrix {
        Map<String, Map<Phase, List<String>>> copy = new LinkedHashMap<>();
        if (cells != null) {
            cells.forEach((row, byPhase) -> {
                Map<Phase, List<String>> phases = new EnumMap<>(Phase.class);
                byPhase.forEach((phase, ids) -> phases.put(phase, List.copyOf(ids)));
                copy.put(row, Collections.unmodifiableMap(phases));
            });
        }
        cells = Collections.unmodifiableMap(copy);
        Map<Phase, Set<String>> out = new EnumMap<>(Phase.class);
        if (excluded != null) {
            excluded.forEach((phase, ids) -> {
                if (!ids.isEmpty()) {
                    out.put(phase, Collections.unmodifiableSet(new LinkedHashSet<>(ids)));
                }
            });
        }
        excluded = Collections.unmodifiableMap(out);
    }

    /** The mods {@code phase} never mounts; empty when none. */
    public Set<String> excluded(Phase phase) {
        return phase == null ? Set.of() : excluded.getOrDefault(phase, Set.of());
    }

    /** This matrix with {@code ids} excluded in {@code phase} too. */
    public ModMatrix excluding(Phase phase, String... ids) {
        Map<Phase, Set<String>> more = new EnumMap<>(Phase.class);
        excluded.forEach((p, set) -> more.put(p, new LinkedHashSet<>(set)));
        more.computeIfAbsent(phase, p -> new LinkedHashSet<>()).addAll(List.of(ids));
        return new ModMatrix(cells, more);
    }

    /** {@code mods} without the ones {@code phase} excludes, in their order: the last step of every composition. */
    public List<String> without(Phase phase, List<String> mods) {
        Set<String> out = excluded(phase);
        return out.isEmpty() ? mods : mods.stream().filter(mod -> !out.contains(mod)).toList();
    }

    /** Both matrices' mods on every cell, this one's first, each once; the exclusions of both. */
    public ModMatrix union(ModMatrix other) {
        Map<String, Map<Phase, List<String>>> rows = new LinkedHashMap<>();
        cells.forEach((row, byPhase) -> rows.put(row, new EnumMap<>(byPhase)));
        other.cells.forEach((row, byPhase) -> byPhase.forEach((phase, ids) -> rows
                .computeIfAbsent(row, r -> new EnumMap<>(Phase.class))
                .merge(phase, ids, (a, b) -> List.copyOf(new LinkedHashSet<>(concat(a, b))))));
        return new ModMatrix(rows, unionExcluded(other));
    }

    private Map<Phase, Set<String>> unionExcluded(ModMatrix other) {
        Map<Phase, Set<String>> all = new EnumMap<>(Phase.class);
        excluded.forEach((p, set) -> all.put(p, new LinkedHashSet<>(set)));
        other.excluded.forEach((p, set) -> all.computeIfAbsent(p, x -> new LinkedHashSet<>()).addAll(set));
        return all;
    }

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    public static ModMatrix empty() {
        return new ModMatrix(Map.of());
    }

    /** The mods of one row in one phase; empty for a cell nobody set. */
    public List<String> cell(String row, Phase phase) {
        Map<Phase, List<String>> byPhase = cells.get(row);
        return byPhase == null ? List.of() : byPhase.getOrDefault(phase, List.of());
    }

    /** This matrix with every cell {@code override} names replacing its own; an empty cell clears it. */
    public ModMatrix overlay(ModMatrix override) {
        Map<String, Map<Phase, List<String>>> rows = new LinkedHashMap<>();
        cells.forEach((row, byPhase) -> rows.put(row, new EnumMap<>(byPhase)));
        override.cells.forEach((row, byPhase) -> rows.computeIfAbsent(row, r -> new EnumMap<>(Phase.class))
                .putAll(byPhase));
        return new ModMatrix(rows, unionExcluded(override));
    }

    /** Wire shape: {@code {bug: {review: ["rule-enforcer"], ...}, touches-ui: {...}}}, rows in the matrix's order. */
    public Map<String, Object> toWire() {
        Map<String, Object> rows = new LinkedHashMap<>();
        for (String row : rowNames()) {
            Map<Phase, List<String>> byPhase = cells.get(row);
            if (byPhase != null) {
                Map<String, List<String>> wire = new LinkedHashMap<>();
                byPhase.forEach((phase, ids) -> wire.put(phase.wire(), ids));
                rows.put(row, wire);
            }
        }
        if (!excluded.isEmpty()) {
            Map<String, List<String>> wire = new LinkedHashMap<>();
            excluded.forEach((phase, ids) -> wire.put(phase.wire(), List.copyOf(ids)));
            rows.put(EXCLUDED_ROW, wire);
        }
        return rows;
    }

    /** A caller's override, validated like the roles: known rows, phase wire values, kebab-case ids, at most 20. */
    public static ModMatrix fromWire(Map<String, Map<String, List<String>>> rows) {
        if (rows == null) {
            return empty();
        }
        List<String> known = rowNames();
        Map<String, Map<Phase, List<String>>> cells = new LinkedHashMap<>();
        Map<Phase, Set<String>> excluded = new EnumMap<>(Phase.class);
        rows.forEach((row, byPhase) -> {
            if (EXCLUDED_ROW.equals(row)) {
                if (byPhase != null) {
                    byPhase.forEach((phase, ids) -> excluded.put(Phase.fromWire(phase), new LinkedHashSet<>(ids(ids))));
                }
                return;
            }
            if (!known.contains(row)) {
                throw invalid("Unknown mods row: " + row + ". One of: " + String.join(", ", known));
            }
            Map<Phase, List<String>> parsed = new EnumMap<>(Phase.class);
            if (byPhase != null) {
                byPhase.forEach((phase, ids) -> parsed.put(Phase.fromWire(phase), ids(ids)));
            }
            cells.put(row, parsed);
        });
        return new ModMatrix(cells, excluded);
    }

    /** Every row a mod may be mounted on: the role matrix's rows, then the signals. */
    static List<String> rowNames() {
        List<String> names = new ArrayList<>(RoleMatrix.rowKeys());
        Arrays.stream(Signal.values()).map(Signal::wire).forEach(names::add);
        return names;
    }

    private static List<String> ids(List<String> raw) {
        List<String> ids = raw == null ? List.of() : List.copyOf(new LinkedHashSet<>(raw));
        if (ids.size() > MAX_MODS_PER_CELL) {
            throw invalid("At most " + MAX_MODS_PER_CELL + " mods per cell");
        }
        ids.forEach(ModMatrix::requireModId);
        return ids;
    }

    /** Is {@code id} a mod id: kebab-case and at most 64 characters. */
    static boolean isModId(String id) {
        return id != null && id.length() <= MAX_MOD_ID && MOD_ID.matcher(id).matches();
    }

    static void requireModId(String id) {
        if (!isModId(id)) {
            throw invalid("A mod is a kebab-case id such as \"rule-enforcer\", not: " + id);
        }
    }

    private static OfficiumException invalid(String message) {
        return OfficiumException.badRequest("invalid_role_matrix", message);
    }
}
