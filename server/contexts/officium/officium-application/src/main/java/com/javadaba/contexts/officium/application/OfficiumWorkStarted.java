package com.javadaba.contexts.officium.application;

import java.util.UUID;

/**
 * A person or their agent created a project or a card in Officium (JAVA-3012). Fired after the write; an
 * observer elsewhere decides what it counts for. Carries the account and nothing else.
 */
public record OfficiumWorkStarted(UUID accountId, Kind kind) {

    public enum Kind {
        PROJECT, CARD
    }
}
