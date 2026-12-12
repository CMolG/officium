package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2156: a send-back that names failed holdout checks, and what the period's verdicts add up to. */
class HoldoutSendBackTest {

    private static ReviewReturns.Request failing(List<String> reasons, Boolean visibleCriteriaMet) {
        return new ReviewReturns.Request(reasons, "H1 failed", null, List.of(), List.of("H1"), visibleCriteriaMet);
    }

    @Test
    void aFailedHoldoutCheckNeedsAcceptanceUnmetAndTheVisibleCriteriaVerdict() {
        assertThatThrownBy(() -> ReviewReturns.require(Status.REVIEW, Status.DOING,
                failing(List.of("other"), true), ActorKind.PERSON, List.of()))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo("holdout_verdict_incomplete"));
        assertThatThrownBy(() -> ReviewReturns.require(Status.REVIEW, Status.DOING,
                failing(List.of("acceptance-unmet"), null), ActorKind.PERSON, List.of()))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo("holdout_verdict_incomplete"));
        assertThat(ReviewReturns.require(Status.REVIEW, Status.DOING,
                failing(List.of("acceptance-unmet"), false), ActorKind.PERSON, List.of())).isPresent();
    }

    @Test
    void aSendBackWithoutHoldoutFailuresIsAsBefore() {
        assertThat(ReviewReturns.require(Status.REVIEW, Status.DOING,
                new ReviewReturns.Request(List.of("other"), "x", null), ActorKind.PERSON, List.of())).isPresent();
    }

    @Test
    void theTallySeparatesFailuresOnlyAHoldoutCaughtFromThoseNobodyCouldVerify() {
        UUID sendBack = UUID.randomUUID();
        UUID approval = UUID.randomUUID();
        List<HoldoutVerdict> rows = List.of(row(sendBack, "H1", "fail", true),
                row(sendBack, "H2", "not verified", true),
                row(approval, "H1", "pass", null), row(approval, "H2", "pass", null));
        assertThat(HoldoutTally.of(rows)).isEqualTo(new HoldoutTally.Counts(2, 1, 1, 3, 1, 1));
        assertThat(HoldoutTally.of(List.of())).isEqualTo(new HoldoutTally.Counts(0, 0, 0, 0, 0, 0));
    }

    private static HoldoutVerdict row(UUID exit, String label, String verdict, Boolean visibleCriteriaMet) {
        return new HoldoutVerdict(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), exit,
                HoldoutVerdict.ExitKind.SEND_BACK, UUID.randomUUID(), label, verdict, visibleCriteriaMet, null,
                Instant.EPOCH);
    }
}
