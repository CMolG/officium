package com.javadaba.contexts.officium.domain;

import java.time.Instant;

/**
 * Who reads a card's text (card://JAVA-871). A security card is restricted until it is completed: its owner and
 * editors read it, everyone else sees a placeholder. This is the one place that decides it.
 *
 * <p>{@code liftedAt} is when the project owner lifted the restriction on this one card, null when they did not.
 * A {@code rejected} card stays restricted, because a discarded fix does not close the hole.
 */
public final class CardVisibility {

    /** The title a reader who cannot read the card sees. */
    public static final String PLACEHOLDER_TITLE = "Restricted security card";

    /** How a card reads for one caller. */
    public enum Level {
        OPEN("open"), RESTRICTED("restricted"), REDACTED("redacted");

        private final String wire;

        Level(String wire) {
            this.wire = wire;
        }

        public String wire() {
            return wire;
        }
    }

    private CardVisibility() {
    }

    public static boolean restricted(Category category, Status status, Instant liftedAt) {
        return category == Category.SECURITY && status != Status.DONE && liftedAt == null;
    }

    public static boolean restricted(Card card, Instant liftedAt) {
        return restricted(card.category(), card.status(), liftedAt);
    }

    public static boolean readableBy(Card card, Instant liftedAt, Role role) {
        return !restricted(card, liftedAt) || role.atLeast(Role.EDITOR);
    }

    public static Level levelFor(Card card, Instant liftedAt, Role role) {
        if (!restricted(card, liftedAt)) {
            return Level.OPEN;
        }
        return role.atLeast(Role.EDITOR) ? Level.RESTRICTED : Level.REDACTED;
    }
}
