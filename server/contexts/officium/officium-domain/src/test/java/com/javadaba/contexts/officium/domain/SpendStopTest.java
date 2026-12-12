package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpendStopTest {

    private static final Instant NOW = Instant.parse("2026-11-13T10:00:00Z");

    private SpendStop stop() {
        return SpendStop.open(UUID.randomUUID(), UUID.randomUUID(), 12.5, 10, SpendCapSettings.Unit.USD, "s1", "m1",
                NOW);
    }

    @Test
    void aNewStopIsOpen() {
        assertTrue(stop().isOpen());
    }

    @Test
    void aRaiseAboveTheSpendClosesItAndKeepsTheNewCap() {
        SpendStop answered = stop().answered(SpendStop.Answer.RAISE, 20.0, NOW);
        assertEquals(SpendStop.Answer.RAISE, answered.answer());
        assertEquals(20.0, answered.newCap());
    }

    @Test
    void aRaiseAtOrBelowTheSpendIsRefused() {
        assertThrows(OfficiumException.class, () -> stop().answered(SpendStop.Answer.RAISE, 12.5, NOW));
        assertThrows(OfficiumException.class, () -> stop().answered(SpendStop.Answer.RAISE, null, NOW));
    }

    @Test
    void replanAndRejectCarryNoCap() {
        assertNull(stop().answered(SpendStop.Answer.REPLAN, 99.0, NOW).newCap());
        assertEquals(SpendStop.Answer.REJECT, stop().answered(SpendStop.Answer.REJECT, null, NOW).answer());
    }

    @Test
    void anAnsweredStopCannotBeAnsweredAgain() {
        SpendStop answered = stop().answered(SpendStop.Answer.REPLAN, null, NOW);
        assertThrows(OfficiumException.class, () -> answered.answered(SpendStop.Answer.REJECT, null, NOW));
    }

    @Test
    void wireAnswersRoundTripAndUnknownIsRefused() {
        assertEquals(SpendStop.Answer.REPLAN, SpendStop.Answer.fromWire("replan"));
        assertThrows(OfficiumException.class, () -> SpendStop.Answer.fromWire("nope"));
    }
}
