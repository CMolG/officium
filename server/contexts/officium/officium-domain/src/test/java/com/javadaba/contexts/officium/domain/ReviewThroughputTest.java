package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2844: approvals, approvals per loop slot hour and the review rounds of a period. */
class ReviewThroughputTest {

    private static final UUID PROJECT = UUID.randomUUID();
    private static final Actor AGENT = Actor.agent(UUID.randomUUID(), "Claude Code (t)");
    private static final Instant T0 = Instant.parse("2026-10-10T00:00:00Z");
    private static final Instant END = T0.plus(Duration.ofDays(1));

    private final List<ReviewOutcome> outcomes = new ArrayList<>();
    private final List<DeliveryFlow.Move> moves = new ArrayList<>();
    private final List<CardTimeEntry> time = new ArrayList<>();

    private static Instant at(int minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private void review(UUID card, int minute, ReviewOutcome.Verdict verdict) {
        outcomes.add(new ReviewOutcome(UUID.randomUUID(), PROJECT, card, at(minute), AGENT, "code-reviewer",
                Status.REVIEW, Status.DEPLOY, verdict, List.of(), Map.of(), null, null));
    }

    private void move(UUID card, int minute, Status to) {
        moves.add(new DeliveryFlow.Move(card, to, at(minute), AGENT));
    }

    private void session(double hours, String kind) {
        time.add(new CardTimeEntry(UUID.randomUUID(), UUID.randomUUID(), LocalDate.of(2026, 10, 10), hours, "agent",
                null, null, T0, TimeSource.AGENT_SESSION, TimeConcept.WORK, null, null, null, null, null, null, null,
                null, null, kind, null, null));
    }

    private ReviewThroughput result() {
        return ReviewThroughput.of(outcomes, moves, time, T0, END);
    }

    @Test
    void anApprovalIsTheFirstArrivalAtDeployOrDoneAfterReviewAndAReopenedCardCountsOnce() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID neverReviewed = UUID.randomUUID();
        move(a, 1, Status.REVIEW);
        move(a, 2, Status.DEPLOY);
        move(a, 3, Status.DOING);
        move(a, 4, Status.REVIEW);
        move(a, 5, Status.DONE);
        move(b, 1, Status.REVIEW);
        move(b, 2, Status.DONE);
        move(neverReviewed, 3, Status.DONE);

        assertThat(result().approvals()).isEqualTo(2);
    }

    @Test
    void approvalsPerSlotHourDividesByLoopAgentHoursOnly() {
        UUID a = UUID.randomUUID();
        move(a, 1, Status.REVIEW);
        move(a, 2, Status.DONE);
        session(1.5, "loop");
        session(0.5, "loop");
        session(8, "interactive");

        ReviewThroughput throughput = result();

        assertThat(throughput.loopAgentHours()).isEqualTo(2.0);
        assertThat(throughput.approvalsPerSlotHour()).isEqualTo(0.5);
    }

    @Test
    void noLoopHoursMeansNoRatherThanADivisionByZero() {
        assertThat(result().approvalsPerSlotHour()).isNull();
    }

    @Test
    void roundsSplitReviewsApprovalsAndSendBacksByTheCardsNthReviewWithThreeAndUpTogether() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        review(a, 1, ReviewOutcome.Verdict.SENT_BACK);
        review(a, 2, ReviewOutcome.Verdict.SENT_BACK);
        review(a, 3, ReviewOutcome.Verdict.SENT_BACK);
        review(a, 4, ReviewOutcome.Verdict.APPROVED);
        review(b, 5, ReviewOutcome.Verdict.APPROVED);

        assertThat(result().rounds()).extracting(ReviewThroughput.Round::round, ReviewThroughput.Round::reviews,
                ReviewThroughput.Round::approvals, ReviewThroughput.Round::sendBacks).containsExactly(
                        org.assertj.core.api.Assertions.tuple("1", 2, 1, 1),
                        org.assertj.core.api.Assertions.tuple("2", 1, 0, 1),
                        org.assertj.core.api.Assertions.tuple("3+", 2, 1, 1));
    }

    @Test
    void aRoundIsCountedByTheCardsWholeHistoryEvenWhenItsEarlierReviewsFellBeforeThePeriod() {
        UUID a = UUID.randomUUID();
        review(a, -60, ReviewOutcome.Verdict.SENT_BACK);
        review(a, 5, ReviewOutcome.Verdict.APPROVED);

        assertThat(result().rounds()).extracting(ReviewThroughput.Round::round, ReviewThroughput.Round::reviews)
                .containsExactly(org.assertj.core.api.Assertions.tuple("1", 0),
                        org.assertj.core.api.Assertions.tuple("2", 1),
                        org.assertj.core.api.Assertions.tuple("3+", 0));
    }
}
