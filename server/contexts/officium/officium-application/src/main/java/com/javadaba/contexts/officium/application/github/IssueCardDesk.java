package com.javadaba.contexts.officium.application.github;

import com.javadaba.contexts.officium.domain.Status;

import java.util.Optional;
import java.util.UUID;

/** The board as the GitHub issue intake sees it (JAVA-2158): open a card, read its phase, reject it. */
public interface IssueCardDesk {

    /** Opens a card in Refine for an issue. {@code clientKey} makes a repeat answer the same card. */
    Opened open(UUID projectId, String title, String description, String clientKey, boolean bug);

    Optional<Status> statusOf(UUID projectId, UUID cardId);

    /** True while an open card for a person blocks this one: the issue shows {@code officium:needs-you}. */
    default boolean waitingOnPerson(UUID projectId, UUID cardId) {
        return false;
    }

    /** Rejects the card as not needed; the reporter closing their own issue is the reason. */
    void rejectNotNeeded(UUID projectId, UUID cardId, String note);

    record Opened(UUID cardId, String key) {
    }
}
