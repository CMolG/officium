package com.javadaba.contexts.officium.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Where a market item may land in a project's action matrix (card://JAVA-1925). Pure: the caller reads the phases the
 * item declares from the catalog (a role's {@code phase-*} tag, a mod's roles, a step's Action), and this says, for
 * every phase, whether it fits and why, so the dialog and the server answer with one rule.
 */
public final class ImportFit {

    private ImportFit() {
    }

    public static List<PhaseFit> of(MatrixOptionKind kind, Set<Phase> declared) {
        return Arrays.stream(Phase.values()).map(phase -> declared.contains(phase)
                ? new PhaseFit(phase, true, "Beside the roles " + label(phase) + " has, as an option")
                : new PhaseFit(phase, false, "Not a match: " + reason(kind, declared))).toList();
    }

    private static String reason(MatrixOptionKind kind, Set<Phase> declared) {
        if (declared.isEmpty()) {
            return "it declares no phase";
        }
        String phases = declared.stream().sorted().map(Phase::wire).collect(Collectors.joining(" and "));
        return switch (kind) {
            case ROLE -> "it is " + article(phases) + " " + phases + " role";
            case STEP -> "it is " + article(phases) + " " + phases + " step";
            case MOD -> "it attaches to " + phases + " roles";
        };
    }

    private static String article(String word) {
        return "aeiou".indexOf(word.charAt(0)) >= 0 ? "an" : "a";
    }

    private static String label(Phase phase) {
        return phase.wire().substring(0, 1).toUpperCase() + phase.wire().substring(1);
    }
}
