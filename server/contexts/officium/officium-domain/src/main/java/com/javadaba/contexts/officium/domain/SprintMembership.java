package com.javadaba.contexts.officium.domain;

import java.util.UUID;

/**
 * The sprint a card is in (JAVA-2185): its own, else its epic's. Planning an epic only reads through to its
 * cards, never rewrites them, so a card a person planned elsewhere keeps that sprint. The SQL twin is
 * {@code EffectiveSprint}; a test ties the two.
 */
public final class SprintMembership {

    private SprintMembership() {
    }

    /** The card's own sprint, else {@code epicSprint} (null when it has no live epic or the epic is in none). */
    public static UUID effective(UUID ownSprint, UUID epicSprint) {
        return ownSprint != null ? ownSprint : epicSprint;
    }
}
