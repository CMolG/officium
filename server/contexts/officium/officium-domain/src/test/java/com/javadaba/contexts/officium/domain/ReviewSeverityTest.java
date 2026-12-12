package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2614: a send-back's severity, and the escalation after two failed fixes. */
class ReviewSeverityTest {

    private static ReviewReturns.Request request(String severity) {
        return new ReviewReturns.Request(List.of("tests-missing-or-red"), "The ledger test is red", "code-reviewer",
                List.of(), List.of(), null, severity);
    }

    @Test
    void aSendBackNamesP0OrP1AndAP2IsRefusedWithTheRubricsReason() {
        assertThat(ReviewReturns.require(Status.REVIEW, Status.TODO, request("P1"), ActorKind.AGENT, List.of())
                .orElseThrow().severity()).isEqualTo(ReviewSeverity.P1);
        assertThat(ReviewReturns.require(Status.REVIEW, Status.TODO, request("p0"), ActorKind.AGENT, List.of())
                .orElseThrow().severity()).isEqualTo(ReviewSeverity.P0);
        assertThatThrownBy(() -> ReviewReturns.require(Status.REVIEW, Status.TODO, request("P2"), ActorKind.AGENT,
                List.of())).hasMessageContaining("A P2 finding never sends a card back");
        assertThatThrownBy(() -> ReviewSeverity.fromWire("P3")).hasMessageContaining("P0 or P1");
    }

    @Test
    void aSendBackFromBeforeTheRubricHasNoSeverity() {
        assertThat(ReviewReturns.require(Status.REVIEW, Status.TODO, request(null), ActorKind.AGENT, List.of())
                .orElseThrow().severity()).isNull();
    }

    @Test
    void fromTheSecondFailedFixTheEffortStepsUpOnceAndMaxStays() {
        assertThat(ReviewSeverity.escalated("high", 0)).isEqualTo("high");
        assertThat(ReviewSeverity.escalated("high", 1)).isEqualTo("high");
        assertThat(ReviewSeverity.escalated("high", 2)).isEqualTo("xhigh");
        assertThat(ReviewSeverity.escalated("medium", 3)).isEqualTo("high");
        assertThat(ReviewSeverity.escalated("max", 2)).isEqualTo("max");
        assertThat(ReviewSeverity.escalated(null, 2)).isNull();
    }
}
