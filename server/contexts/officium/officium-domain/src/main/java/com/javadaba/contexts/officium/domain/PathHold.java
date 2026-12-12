package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * A card held because its branch changed protected paths (card://JAVA-2159): the paths and the entries that cover them,
 * who reported them and the head they were read at. One is open per card until a person allows or sends it back.
 */
public record PathHold(UUID id, UUID projectId, UUID cardId, List<ProtectedPaths.Hit> hits, int more, Source source,
        String head, Instant heldAt, Answer answer, Instant answeredAt, String note) {

    /** Who read the branch: the push webhook (Cloud) or the autoloop's integrate (Local). */
    public enum Source {
        WEBHOOK, INTEGRATE;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Source fromWire(String value) {
            return valueOf(value.toUpperCase(Locale.ROOT));
        }
    }

    /** The person's two answers. */
    public enum Answer {
        ALLOW, SEND_BACK;

        public String wire() {
            return this == ALLOW ? "allow" : "sendBack";
        }

        public static Answer fromWire(String value) {
            for (Answer answer : values()) {
                if (answer.wire().equals(value)) {
                    return answer;
                }
            }
            throw OfficiumException.badRequest("protected_paths_answer_invalid", "The answer is allow or sendBack");
        }
    }

    public PathHold {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(cardId, "cardId");
        Objects.requireNonNull(source, "source");
        hits = List.copyOf(hits);
    }

    public static PathHold open(UUID projectId, UUID cardId, ProtectedPaths.Judgment judgment, Source source,
            String head, Instant now) {
        return new PathHold(UUID.randomUUID(), projectId, cardId, judgment.hits(), judgment.more(), source,
                head == null || head.isBlank() ? null : ThirdPartyText.singleLine(head, 64), now, null, null, null);
    }

    public boolean open() {
        return answer == null;
    }

    public PathHold answered(Answer given, String note, Instant at) {
        return new PathHold(id, projectId, cardId, hits, more, source, head, heldAt, given, at, note);
    }

    /** The text a person reads: each path with its glob and reason, and a count of what was left out. */
    public String describe() {
        StringBuilder text = new StringBuilder();
        hits.forEach(hit -> text.append("- `").append(hit.path()).append("` (").append(hit.glob()).append("): ")
                .append(hit.reason()).append('\n'));
        if (more > 0) {
            text.append("- and ").append(more).append(" more\n");
        }
        return text.toString().strip();
    }
}
