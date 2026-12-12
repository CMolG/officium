package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ExecutionPointTest {

    private static ExecutionPoint point(List<String> mods, String harness, String release) {
        return new ExecutionPoint("p1", "eco", "feature", "action", "core-implementer", "claude-sonnet-5-5", "medium",
                mods, "write", "JAVA-1823@1", harness, release);
    }

    @Test
    void twoCardsOfOneCellUnderDifferentModsAreTwoPoints() {
        assertNotEquals(point(List.of("test-driven"), "h1", "r1").id(),
                point(List.of("test-driven", "resilient-backend"), "h1", "r1").id());
    }

    @Test
    void theSameConfigurationBuiltTwiceIsOnePoint() {
        // Nothing time-shaped is a field: two days build the same record, so the same id.
        assertEquals(point(List.of("test-driven"), "h1", "r1").id(), point(List.of("test-driven"), "h1", "r1").id());
        assertEquals(64, point(List.of(), null, null).id().length());
    }

    @Test
    void theOrderAndRepetitionOfModsDoNotChangeThePoint() {
        assertEquals(point(List.of("a", "b"), "h", "r").id(), point(List.of("b", "a", "a"), "h", "r").id());
    }

    @Test
    void aMissingHarnessOrReleaseIsAStablePartOfThePoint() {
        assertEquals(point(List.of(), null, null).id(), point(List.of(), null, null).id());
        assertNotEquals(point(List.of(), null, null).id(), point(List.of(), "h", null).id());
        assertNotEquals(point(List.of(), null, null).id(), point(List.of(), null, "r").id());
    }

    @Test
    void anAbsentFieldIsNotTheSameAsAnEmptyOne() {
        assertNotEquals(point(List.of(), null, null).id(), point(List.of(), "", null).id());
    }
}
