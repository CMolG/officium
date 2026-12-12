package com.javadaba.contexts.officium.domain;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a project that executes by epic mounts its mods by phase (card://JAVA-2611, spec Part II Wave 2): the contract
 * and test discipline is planned in Refine, the specialist checks run in Review by the surface a card touches, and the
 * action phase does not review itself, because the epic is reviewed whole after its sweep. Added on top of the
 * project's own cells (a union, never a replacement) by {@link ImplementerMatrix#apply}; a project still excludes or
 * adds its own through its matrix.
 */
public final class PhaseModDefaults {

    /** The mod the epic action phase never mounts: the epic's own Review phase is the review. */
    public static final String SELF_REVIEW = "self-review";

    /** Refine and Review placements, by row (category, or the signal a card carries) and phase. */
    public static final ModMatrix PLACEMENTS = build();

    private PhaseModDefaults() {
    }

    private static ModMatrix build() {
        Map<String, Map<Phase, List<String>>> rows = new LinkedHashMap<>();
        for (String row : RoleMatrix.rowKeys()) {
            if (ImplementerMatrix.RESEARCH_ROWS.contains(row)) {
                continue;
            }
            Map<Phase, List<String>> cell = new EnumMap<>(Phase.class);
            boolean contracts = row.equals(Category.FEATURE.wire()) || row.equals(Category.ENHANCEMENT.wire());
            cell.put(Phase.REFINE, contracts ? List.of("test-driven", "api-contract-first") : List.of("test-driven"));
            cell.put(Phase.REVIEW, List.of("regression-sentinel"));
            rows.put(row, cell);
        }
        rows.put(Signal.TOUCHES_DATA_SCHEMA.wire(), Map.of(Phase.REFINE, List.of("db-migrations-safe")));
        rows.put(Signal.TOUCHES_AUTH_PERMISSIONS_OR_PERSONAL_DATA.wire(),
                Map.of(Phase.REVIEW, List.of("security-hardened")));
        rows.put(Signal.TOUCHES_UI.wire(), Map.of(Phase.REVIEW, List.of("a11y-enforcer")));
        return new ModMatrix(rows).excluding(Phase.ACTION, SELF_REVIEW);
    }
}
