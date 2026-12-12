package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * One holdout check of a card (card://JAVA-2156): an acceptance scenario in words, or a command, written at Refine and
 * kept apart from the card's description so the session that builds the card never receives it. {@code label} is
 * {@code H1}..{@code Hn} by position; the reviewer answers each label.
 */
public record HoldoutCheck(UUID id, UUID projectId, UUID cardId, String label, Kind kind, String text, int position,
        Actor author, Instant createdAt, Instant updatedAt) {

    public static final int MAX_CHECKS = 20;
    public static final int MAX_TEXT = 2_000;

    /** What the text is: a scenario to judge, or a command to run. */
    public enum Kind {
        SCENARIO, COMMAND;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Kind fromWire(String wire) {
            for (Kind kind : values()) {
                if (kind.wire().equals(wire)) {
                    return kind;
                }
            }
            throw OfficiumException.badRequest("holdout_check_kind_invalid",
                    "A holdout check's kind is `scenario` or `command`, not `" + wire + "`");
        }
    }

    /** The label of the check at {@code position} (0-based): {@code H1} for the first. */
    public static String labelAt(int position) {
        return "H" + (position + 1);
    }

    /** A check's text, stripped and within its bound. */
    public static String requireText(String text) {
        if (text == null || text.isBlank()) {
            throw OfficiumException.badRequest("holdout_check_text_required", "A holdout check needs its text");
        }
        String stripped = text.strip();
        if (stripped.length() > MAX_TEXT) {
            throw OfficiumException.badRequest("holdout_check_text_too_long", "A holdout check's text is at most "
                    + MAX_TEXT + " characters; this has " + stripped.length());
        }
        return stripped;
    }
}
