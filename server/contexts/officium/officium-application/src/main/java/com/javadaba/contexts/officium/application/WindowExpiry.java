package com.javadaba.contexts.officium.application;

import java.time.Duration;

/** How long a silent agent window stays in the list (JAVA-2082). */
final class WindowExpiry {

    /**
     * A window with no waiter, no current card and nothing queued leaves the list after this: a closed terminal
     * never says so. Above a waiter's 30 s backoff cap plus one poll, so an API restart or a network blip does
     * not drop a live window; one that comes back registers again.
     */
    static final Duration EXPIRE_AFTER = Duration.ofMinutes(3);

    /** A window that was handed a card is forgotten after this, however long it stays silent. */
    static final Duration FORGET_AFTER = Duration.ofDays(1);

    private WindowExpiry() {
    }

    static Duration silenceAllowed(boolean handedACard) {
        return handedACard ? FORGET_AFTER : EXPIRE_AFTER;
    }
}
