package com.javadaba.contexts.officium.domain;

import java.util.regex.Pattern;

/**
 * An agent's {@code human} card is a wall a person answers, so it is born with its answer shape (JAVA-1783): a
 * form ({@code cards.attachForm}, or a form in {@code cards.create} or {@code cards.requestHuman}), or a line
 * {@code No form: <reason>} saying why it has none. The rule was held only by the prompt, and agents kept
 * creating walls with free-text questions, so the board refuses the card instead. A person creating a card is
 * never refused: they own the board.
 */
public final class HumanCardContract {

    private static final Pattern NO_FORM = CategoryContracts.labeledLine("No form");

    private HumanCardContract() {
    }

    /**
     * Refuses an agent's {@code human} card with neither a form nor a {@code No form:} line in its description.
     *
     * @param hasForm whether the card is born with a form, or gets one in the same call
     */
    public static void requireForm(ActorKind actor, Executor executor, boolean hasForm, String description) {
        if (actor != ActorKind.AGENT || executor != Executor.HUMAN || hasForm
                || CategoryContracts.hasLine(NO_FORM, description)) {
            return;
        }
        throw OfficiumException.conflict(CategoryContracts.CONTRACT_UNMET, "human card contract: a card a person "
                + "answers needs its answer shape. Give it a form (cards.attachForm, or the form argument of "
                + "cards.create or cards.requestHuman), or say why it has none with a line \"No form: <reason>\" "
                + "in its description.");
    }

    /**
     * Where the project keeps wake reasons (JAVA-1831), refuses an agent's {@code human} card that names none: a
     * {@code reason} argument, or a {@code Wakes a person:} line. A person, a non-human card and an empty list
     * return at once.
     *
     * @param reasonArg the {@code reason} argument, or {@code null}
     * @return the reason's name to write as the description's line, or {@code null} when nothing needs writing
     */
    public static String requireReason(ActorKind actor, Executor executor, WakeReasons.Listing list,
            String reasonArg, String description) {
        if (actor != ActorKind.AGENT || executor != Executor.HUMAN || list == null || !list.enabled()) {
            return null;
        }
        if (reasonArg != null && !reasonArg.isBlank()) {
            return WakeReasons.find(list, reasonArg).map(WakeReasons.Reason::name)
                    .orElseThrow(() -> required("reason \"" + reasonArg + "\" is not on the project's list.", list));
        }
        if (WakeReasons.named(list, description).isPresent()) {
            return null;
        }
        throw required("a card that wakes a person names why.", list);
    }

    private static WakeReasons.RequiredException required(String what, WakeReasons.Listing list) {
        return new WakeReasons.RequiredException("wake reason contract: " + what + " Give the reason argument "
                + "(cards.requestHuman, cards.create, cards.setExecutor), or a line \"Wakes a person: <reason>\" in "
                + "the description. The project's reasons: " + String.join("; ", list.reasons().stream()
                        .map(r -> r.id() + " (" + r.name() + ")").toList())
                + ".", list.reasons());
    }
}
