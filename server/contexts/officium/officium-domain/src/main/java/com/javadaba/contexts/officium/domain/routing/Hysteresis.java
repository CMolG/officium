package com.javadaba.contexts.officium.domain.routing;

/**
 * Anti-flapping (card://JAVA-2608): a cell's model changes only when a challenger beats the incumbent's utility by at
 * least {@code margin} (relative, 7% by default) in {@code cycles} consecutive evaluations (3 by default). A changed
 * model costs every session the provider's prompt cache and the loop its predictability, so noise must not flip it.
 * A miss, or another challenger, starts the streak again. Pure: the caller keeps the state between evaluations.
 */
public record Hysteresis(double margin, int cycles) {

    public static final Hysteresis DEFAULT = new Hysteresis(0.07, 3);

    public Hysteresis {
        if (!(margin >= 0) || cycles < 1) {
            throw new IllegalArgumentException("margin >= 0 and at least one cycle");
        }
    }

    /** One cell's state: the model it runs, the challenger on a streak (or null), and how long the streak is. */
    public record State(String incumbent, String challenger, int streak) {

        public static State of(String incumbent) {
            return new State(incumbent, null, 0);
        }
    }

    /**
     * The state after one evaluation in which {@code best} came out best with {@code bestUtility}, and the incumbent
     * scored {@code incumbentUtility}. A utility may be negative (standard's), so the margin is taken on its size.
     */
    public State step(State state, String best, double bestUtility, double incumbentUtility) {
        if (best.equals(state.incumbent())) {
            return State.of(state.incumbent());
        }
        boolean beats = bestUtility - incumbentUtility >= margin * Math.max(Math.abs(incumbentUtility), 1e-12);
        if (!beats) {
            return State.of(state.incumbent());
        }
        int streak = best.equals(state.challenger()) ? state.streak() + 1 : 1;
        return streak >= cycles ? State.of(best) : new State(state.incumbent(), best, streak);
    }
}
