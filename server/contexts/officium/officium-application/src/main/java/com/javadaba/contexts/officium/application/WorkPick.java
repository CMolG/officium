package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.Phase;

/**
 * What {@code cards.next} hands out (card://JAVA-1874): a card, flattened onto the wire exactly as before, and its
 * {@code sweep} when the card is an epic handed out as one unit; null for every card worked alone, so a project that
 * executes card by card reads the same answer it always did plus {@code sweep: null}.
 */
public record WorkPick(@JsonUnwrapped CardView card, SweepView sweep) {

    static WorkPick alone(CardView card) {
        return new WorkPick(card, null);
    }

    /**
     * Whether a unit has anything for a session now: an epic with no sweep, or an action sweep that names nothing to
     * build, has not (its session could only release it: a launch spent on nothing).
     */
    boolean workable() {
        if (sweep == null) {
            return !Category.EPIC.wire().equals(card.category());
        }
        return !Phase.ACTION.wire().equals(sweep.phase()) || sweep.next() != null;
    }
}
