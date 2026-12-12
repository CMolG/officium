package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-1845: a card's moves cut its time into the phases it was in. */
class TimeSplitPhasesTest {

    private static final UUID CARD = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-11-14T08:00:00Z");

    private static DeliveryFlow.Move move(Status to, int hour) {
        return new DeliveryFlow.Move(CARD, to, T0.plusSeconds(hour * 3600L), null);
    }

    @Test
    void aCardWithNoMovesIsOnePhaseAtItsCurrentStatus() {
        List<TimeSplit.PhaseInterval> phases = TimeSplit.phaseIntervals(List.of(), Status.DOING);

        assertThat(phases).extracting(TimeSplit.PhaseInterval::phase).containsExactly(Status.DOING);
    }

    @Test
    void theFlowIsCutAtEachMove() {
        List<DeliveryFlow.Move> moves = List.of(move(Status.TODO, 1), move(Status.DOING, 2), move(Status.REVIEW, 4),
                move(Status.DEPLOY, 5), move(Status.DONE, 6));

        List<TimeSplit.PhaseInterval> phases = TimeSplit.phaseIntervals(moves, Status.DONE);

        assertThat(phases).extracting(TimeSplit.PhaseInterval::phase).containsSubsequence(Status.REFINE, Status.TODO,
                Status.DOING, Status.REVIEW, Status.DEPLOY);
    }

    @Test
    void aSendBackToTodoIsItsOwnInterval() {
        List<DeliveryFlow.Move> moves = List.of(move(Status.DOING, 1), move(Status.REVIEW, 3), move(Status.TODO, 4),
                move(Status.DOING, 5));

        List<TimeSplit.PhaseInterval> phases = TimeSplit.phaseIntervals(moves, Status.DOING);

        assertThat(phases).extracting(TimeSplit.PhaseInterval::phase).containsSubsequence(Status.TODO, Status.DOING,
                Status.REVIEW, Status.TODO, Status.DOING);
    }
}
