package com.javadaba.contexts.officium.domain;

import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A workflow written by an algorithm instead of a session (card://JAVA-2187): for each phase whose cell the matrix
 * fills for the card, the FIRST eligible role, with the mods the matrix mounts for that role. Nothing is judged, so the
 * drafted workflow answers exactly what the matrix answers: {@link CardRoles} under it gives the same role, run and
 * mods as without it.
 */
public final class MatrixWorkflow {

    private MatrixWorkflow() {
    }

    /** A card's own workflow; empty when the card has no category, so nothing is drafted for it. */
    public static Optional<CardWorkflow> draft(RoleMatrix matrix, ModRules rules, Category category,
            SpikeSubtype subtype, Collection<Signal> signals) {
        Map<Phase, CardWorkflow.Pick> picks = picks(matrix, rules, category, subtype, signals);
        return picks.isEmpty() ? Optional.empty() : Optional.of(new CardWorkflow(picks));
    }

    /** The part of an epic's workflow for its cards of {@code row}: drafted with no signals, so it fits every card. */
    public static Map<Phase, CardWorkflow.Pick> draftPart(RoleMatrix matrix, ModRules rules, String row) {
        return picks(matrix, rules, categoryOf(row), subtypeOf(row), List.of());
    }

    /** An epic's workflow with its own phases drafted and the part for {@code row}. */
    public static CardWorkflow draftEpic(RoleMatrix matrix, ModRules rules, String row) {
        Map<String, Map<Phase, CardWorkflow.Pick>> cards = new LinkedHashMap<>();
        cards.put(row, draftPart(matrix, rules, row));
        return new CardWorkflow(picks(matrix, rules, Category.EPIC, null, List.of()), cards);
    }

    /** {@code workflow} with the part for {@code row} added when it has none; every pick already written stays. */
    public static CardWorkflow extend(CardWorkflow workflow, RoleMatrix matrix, ModRules rules, String row) {
        if (workflow.cards().containsKey(row)) {
            return workflow;
        }
        Map<String, Map<Phase, CardWorkflow.Pick>> cards = new LinkedHashMap<>(workflow.cards());
        cards.put(row, draftPart(matrix, rules, row));
        return new CardWorkflow(workflow.phases(), cards);
    }

    /** The matrix row a card works under: its category's, or the spike's ux-ui one. */
    public static String rowOf(Category category, SpikeSubtype subtype) {
        return RoleMatrix.rowFor(category, subtype);
    }

    private static Map<Phase, CardWorkflow.Pick> picks(RoleMatrix matrix, ModRules rules, Category category,
            SpikeSubtype subtype, Collection<Signal> signals) {
        Map<Phase, CardWorkflow.Pick> picks = new EnumMap<>(Phase.class);
        if (category == null) {
            return picks;
        }
        for (Phase phase : Phase.values()) {
            List<String> eligible = matrix.eligible(category, subtype, phase.status(), signals);
            if (eligible.isEmpty()) {
                continue;
            }
            String role = eligible.get(0);
            List<String> required = rules.required(role);
            List<String> mods = matrix.modsByRole(category, subtype, phase.status(), signals, rules, dropped -> {
            })
                    .getOrDefault(role, List.of()).stream().filter(mod -> !required.contains(mod)).toList();
            picks.put(phase, new CardWorkflow.Pick(role, mods));
        }
        return picks;
    }

    private static Category categoryOf(String row) {
        return RoleMatrix.SPIKE_UX_UI.equals(row) ? Category.SPIKE : Category.fromWire(row);
    }

    private static SpikeSubtype subtypeOf(String row) {
        return RoleMatrix.SPIKE_UX_UI.equals(row) ? SpikeSubtype.UX_UI : null;
    }
}
