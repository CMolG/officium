package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.javadaba.contexts.officium.domain.Status.DEPLOY;
import static com.javadaba.contexts.officium.domain.Status.DOING;
import static com.javadaba.contexts.officium.domain.Status.DONE;
import static com.javadaba.contexts.officium.domain.Status.READY;
import static com.javadaba.contexts.officium.domain.Status.REFINE;
import static com.javadaba.contexts.officium.domain.Status.REJECTED;
import static com.javadaba.contexts.officium.domain.Status.REVIEW;
import static com.javadaba.contexts.officium.domain.Status.TODO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * card://JAVA-379, card://JAVA-2184: an epic's status derives from its checkpoints, with no Review of its own: Deploy
 * once every one is in Deploy or Done, Done once all are.
 */
class EpicStatusTest {

    private static Card card(String key, Category category, Status status, String epic) {
        Instant t0 = Instant.parse("2026-09-30T00:00:00Z");
        return new Card(UUID.randomUUID(), UUID.randomUUID(), key,
                Integer.parseInt(key.substring(key.indexOf('-') + 1)),
                "Title " + key, null, null, status, RunState.IDLE, Priority.MEDIUM, Executor.AI, category, 0, 0,
                epic, List.of(), List.of(), 1, t0, t0, null, null, null, null, null, null, 0, List.of(), null);
    }

    @Test
    void aChildlessEpicIsRefined() {
        assertThat(EpicStatus.derive(List.of())).isEqualTo(REFINE);
    }

    @Test
    void anEpicWhoseCheckpointsHaveNotStartedIsInToDo() {
        assertThat(EpicStatus.derive(List.of(TODO, REFINE))).isEqualTo(TODO);
        assertThat(EpicStatus.derive(List.of(REFINE, REFINE))).isEqualTo(TODO);
    }

    @Test
    void anEpicReachesDeployOnlyWhenEveryCheckpointIsInDeployOrDone() {
        assertThat(EpicStatus.derive(List.of(DEPLOY, DONE))).isEqualTo(DEPLOY);
        assertThat(EpicStatus.derive(List.of(DEPLOY, DEPLOY))).isEqualTo(DEPLOY);
        assertThat(EpicStatus.derive(List.of(REVIEW, DEPLOY))).isEqualTo(DOING);
    }

    @Test
    void anEpicIsInProgressOnceAnyChildHasStarted() {
        assertThat(EpicStatus.derive(List.of(REFINE, DOING))).isEqualTo(DOING);
        assertThat(EpicStatus.derive(List.of(TODO, REVIEW))).isEqualTo(DOING);
        assertThat(EpicStatus.derive(List.of(TODO, DONE))).isEqualTo(DOING);
        assertThat(EpicStatus.derive(List.of(READY, REVIEW))).isEqualTo(DOING);
    }

    @Test
    void everyCheckpointDoneSendsTheEpicToDoneWithNoReviewOfItsOwn() {
        assertThat(EpicStatus.derive(List.of(DONE, DONE))).isEqualTo(DONE);
    }

    @Test
    void anEpicAlreadyWhereItsChildrenPutItStays() {
        assertThat(EpicStatus.follow(DOING, List.of(TODO, DOING))).isEmpty();
        assertThat(EpicStatus.follow(TODO, List.of(TODO, DOING))).contains(DOING);
    }

    @Test
    void anEpicAPersonClosedAfterItsChildrenStaysClosed() {
        assertThat(EpicStatus.follow(DONE, List.of(DONE))).isEmpty();
        assertThat(EpicStatus.follow(DONE, List.of())).isEmpty();
    }

    @Test
    void anEpicInDeployFollowsItsCheckpointsToDoneOnceTheyAreAllDone() {
        assertThat(EpicStatus.follow(DEPLOY, List.of(DONE, DONE))).contains(DONE);
        assertThat(EpicStatus.follow(DEPLOY, List.of(DEPLOY, DONE))).isEmpty();
        assertThat(EpicStatus.follow(REVIEW, List.of(DONE, DONE))).contains(DONE);
    }

    @Test
    void aChildThatReopensOrANewChildPullsAClosedEpicBack() {
        assertThat(EpicStatus.follow(DONE, List.of(DONE, TODO))).contains(DOING);
        assertThat(EpicStatus.follow(DEPLOY, List.of(REFINE))).contains(TODO);
    }

    @Test
    void anOpenEpicThatLosesItsLastChildGoesBackToRefine() {
        assertThat(EpicStatus.follow(DOING, List.of())).contains(REFINE);
    }

    @Test
    void closingAnEpicWithOpenChildrenNamesHowManyAreOpen() {
        assertThatThrownBy(() -> EpicStatus.requireManualMove(DOING, List.of(DONE, TODO, DOING), DONE))
                .isInstanceOfSatisfying(OfficiumException.class,
                        e -> assertThat(e.code()).isEqualTo("epic_children_open"))
                .hasMessageContaining("2 of its 3 children are still open");
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"REFINE", "TODO", "READY", "REVIEW", "DEPLOY"})
    void anyOtherMoveOfAnEpicWithOpenChildrenIsDerived(Status target) {
        assertThatThrownBy(() -> EpicStatus.requireManualMove(DOING, List.of(DONE, TODO), target))
                .isInstanceOfSatisfying(OfficiumException.class,
                        e -> assertThat(e.code()).isEqualTo("epic_status_derived"));
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"REFINE", "TODO", "DOING", "READY", "REVIEW", "DEPLOY"})
    void anEpicWhoseCheckpointsAreAllDoneCanOnlyBeDone(Status target) {
        assertThatThrownBy(() -> EpicStatus.requireManualMove(DONE, List.of(DONE, DONE), target))
                .isInstanceOfSatisfying(OfficiumException.class,
                        e -> assertThat(e.code()).isEqualTo("epic_status_derived"));
    }

    @Test
    void anEpicWhoseCheckpointsAreAllDoneMovesByHandToDone() {
        assertThatCode(() -> EpicStatus.requireManualMove(DEPLOY, List.of(DONE, DONE), DONE))
                .doesNotThrowAnyException();
    }

    @Test
    void anEpicWithACheckpointStillInDeployCanOnlyBeDeployNotDone() {
        assertThatCode(() -> EpicStatus.requireManualMove(DOING, List.of(DEPLOY, DONE), DEPLOY))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> EpicStatus.requireManualMove(DEPLOY, List.of(DEPLOY, DONE), DONE))
                .isInstanceOfSatisfying(OfficiumException.class,
                        e -> assertThat(e.code()).isEqualTo("epic_children_open"));
        assertThatThrownBy(() -> EpicStatus.requireManualMove(DEPLOY, List.of(DEPLOY, DONE), REVIEW))
                .isInstanceOf(OfficiumException.class);
    }

    @Test
    void aRefusedMoveNamesTheCheckpointsThatHoldTheEpic() {
        Card epic = card("JAVA-1", Category.EPIC, DOING, null);
        List<Card> project = List.of(epic, card("JAVA-2", Category.FEATURE, DONE, "JAVA-1"),
                card("JAVA-3", Category.FEATURE, REVIEW, "JAVA-1"), card("JAVA-4", Category.FEATURE, TODO, "JAVA-1"));
        assertThatThrownBy(() -> EpicStatus.requireManualMove(epic, project, DEPLOY))
                .isInstanceOfSatisfying(OfficiumException.class,
                        e -> assertThat(e.code()).isEqualTo("epic_status_derived"))
                .hasMessageContaining("JAVA-3 (review)").hasMessageContaining("JAVA-4 (todo)")
                .hasMessageNotContaining("JAVA-2");
    }

    @Test
    void aChildlessEpicIsLeftToTheChildlessRule() {
        assertThatCode(() -> EpicStatus.requireManualMove(REFINE, List.of(), DONE)).doesNotThrowAnyException();
    }

    // ── rejected children and rejected epics (card://JAVA-1415) ─────────────────────────────────

    @Test
    void aRejectedChildNeverPullsItsEpic() {
        assertThat(EpicStatus.derive(List.of(REJECTED, TODO))).isEqualTo(TODO);
        // Declared after done, a rejected child would otherwise read as "started".
        assertThat(EpicStatus.derive(List.of(REJECTED, REFINE))).isEqualTo(TODO);
        assertThat(EpicStatus.derive(List.of(REJECTED, DONE))).isEqualTo(DONE);
    }

    @Test
    void anEpicWhoseChildrenAreAllRejectedIsPlannedAgain() {
        assertThat(EpicStatus.derive(List.of(REJECTED, REJECTED))).isEqualTo(REFINE);
        assertThat(EpicStatus.follow(REVIEW, List.of(REJECTED))).contains(REFINE);
    }

    @Test
    void aClosedEpicStaysWhereAPersonPutItWhileNoChildIsOpen() {
        assertThat(EpicStatus.follow(REJECTED, List.of(DONE, REJECTED))).isEmpty();
        assertThat(EpicStatus.follow(REJECTED, List.of())).isEmpty();
        assertThat(EpicStatus.follow(DEPLOY, List.of(DONE, REJECTED))).contains(DONE);
        assertThat(EpicStatus.follow(DONE, List.of(REJECTED))).isEmpty();
    }

    @Test
    void aChildReopenedUnderARejectedEpicPullsItBack() {
        assertThat(EpicStatus.follow(REJECTED, List.of(REJECTED, TODO))).contains(TODO);
    }

    @Test
    void anEpicIsRejectedOnlyOnceNoChildIsOpen() {
        assertThatThrownBy(() -> EpicStatus.requireManualMove(DOING, List.of(DONE, TODO, DOING), REJECTED))
                .isInstanceOfSatisfying(OfficiumException.class,
                        e -> assertThat(e.code()).isEqualTo("epic_children_open"))
                .hasMessageContaining("finish or reject its 2 open children first");
        assertThatCode(() -> EpicStatus.requireManualMove(DONE, List.of(DONE, REJECTED), REJECTED))
                .doesNotThrowAnyException();
    }

    @Test
    void aRejectedChildIsClosedForClosingItsEpic() {
        assertThatCode(() -> EpicStatus.requireManualMove(DONE, List.of(DONE, REJECTED), DONE))
                .doesNotThrowAnyException();
    }

    @Test
    void aRejectedEpicIsLeftToTheRejectionRules() {
        assertThatCode(() -> EpicStatus.requireManualMove(REJECTED, List.of(DONE), REFINE)).doesNotThrowAnyException();
    }
}
