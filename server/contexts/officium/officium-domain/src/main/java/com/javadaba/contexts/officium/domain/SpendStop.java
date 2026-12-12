package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * One time a card's run was stopped at its spend cap (card://JAVA-2157): what was spent, the cap in force and the
 * person's answer. At most one stop per card is open at a time; the answer closes it.
 */
public record SpendStop(UUID id, UUID projectId, UUID cardId, double spent, double cap, SpendCapSettings.Unit unit,
        String sessionRef, String machine, Instant stoppedAt, Answer answer, Instant answeredAt, Double newCap) {

    /** What the person decided: raise the cap, plan the card again, or reject it. */
    public enum Answer {
        RAISE, REPLAN, REJECT;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Answer fromWire(String value) {
            for (Answer answer : values()) {
                if (answer.wire().equals(value)) {
                    return answer;
                }
            }
            throw OfficiumException.badRequest("spend_cap_answer_invalid", "Answer raise, replan or reject");
        }
    }

    public SpendStop {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(projectId, "projectId");
        Objects.requireNonNull(cardId, "cardId");
        Objects.requireNonNull(unit, "unit");
        Objects.requireNonNull(stoppedAt, "stoppedAt");
    }

    public static SpendStop open(UUID projectId, UUID cardId, double spent, double cap, SpendCapSettings.Unit unit,
            String sessionRef, String machine, Instant now) {
        return new SpendStop(UUID.randomUUID(), projectId, cardId, spent, cap, unit, sessionRef, machine, now, null,
                null, null);
    }

    public boolean isOpen() {
        return answer == null;
    }

    /** The answered stop. A raise must set a cap above the spend, or the next report would stop the card again. */
    public SpendStop answered(Answer given, Double raisedTo, Instant at) {
        if (!isOpen()) {
            throw OfficiumException.conflict("spend_stop_answered", "This stop was answered already");
        }
        if (given == Answer.RAISE && (raisedTo == null || raisedTo <= spent)) {
            throw OfficiumException.badRequest("spend_cap_raise_too_low",
                    "The new cap must be above the spend of " + spent);
        }
        return new SpendStop(id, projectId, cardId, spent, cap, unit, sessionRef, machine, stoppedAt, given, at,
                given == Answer.RAISE ? raisedTo : null);
    }
}
