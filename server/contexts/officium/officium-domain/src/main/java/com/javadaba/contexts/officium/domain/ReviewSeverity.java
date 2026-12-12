package com.javadaba.contexts.officium.domain;

import java.util.Arrays;

/**
 * The highest severity a send-back names (card://JAVA-2614, the review protocol's rubric): {@code P0} breaks
 * production, data or security; {@code P1} breaks the card's acceptance, its contract or a test. A P2 finding never
 * sends a card back, so it is no value here: a send-back that names it is refused. A send-back from before the rubric,
 * or from a person who names none, has no severity (null), and is worked as before.
 */
public enum ReviewSeverity {
    P0("P0"), P1("P1");

    private final String wire;

    ReviewSeverity(String wire) {
        this.wire = wire;
    }

    public String wire() {
        return wire;
    }

    /** The severity a send-back names; null for none. P2, or anything else, is refused with the rubric's reason. */
    public static ReviewSeverity fromWire(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.strip().toUpperCase(java.util.Locale.ROOT);
        if (v.equals("P2")) {
            throw OfficiumException.badRequest("review_return_severity_p2",
                    "A P2 finding never sends a card back: report it in a comment and approve the card");
        }
        return Arrays.stream(values()).filter(s -> s.wire.equals(v)).findFirst()
                .orElseThrow(() -> OfficiumException.badRequest("review_return_severity_invalid",
                        "`severity` is the send-back's highest finding: P0 or P1"));
    }

    /**
     * The effort a checkpoint is built with after {@code returns} send-backs (card://JAVA-2614): from the second failed
     * fix on, one step above its run's, up to {@code max}. Derived from the stored send-backs, so it holds across
     * restarts and stays the checkpoint's own: its siblings keep their run.
     */
    public static String escalated(String effort, int returns) {
        if (effort == null || returns < 2) {
            return effort;
        }
        Effort[] ladder = Effort.values();
        for (int i = 0; i < ladder.length - 1; i++) {
            if (ladder[i].wire().equals(effort)) {
                return ladder[i + 1].wire();
            }
        }
        return effort;
    }
}
