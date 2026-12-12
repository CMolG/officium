package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.WakeReasons;

/** The wake reason a human card names, for its view (JAVA-1831). */
final class WakeReasonViews {

    private WakeReasonViews() {
    }

    /** The listed reason name the card's description names; {@code null} for a non-human card, no line or no list. */
    static String reasonOf(WakeReasons.Listing list, Card card) {
        return card.executor() != Executor.HUMAN
                ? null
                : WakeReasons.named(list, card.description()).map(WakeReasons.Reason::name).orElse(null);
    }
}
