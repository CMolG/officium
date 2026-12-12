package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2156: an agent's approval answers every holdout check; a fail is a send-back. */
class HoldoutContractTest {

    private static final Actor AUTHOR = Actor.agent(UUID.randomUUID(), "claude");
    private static final List<HoldoutCheck> CHECKS = List.of(check(0), check(1));

    private static HoldoutCheck check(int position) {
        return new HoldoutCheck(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), HoldoutCheck.labelAt(position),
                HoldoutCheck.Kind.SCENARIO, "scenario " + position, position, AUTHOR, Instant.EPOCH, Instant.EPOCH);
    }

    private static Card card(Status status, Executor executor, Category category) {
        Instant now = Instant.EPOCH;
        return new Card(UUID.randomUUID(), UUID.randomUUID(), "OFF-1", 1, "Snake effect", null, null, status,
                RunState.IDLE, Priority.MEDIUM, executor, category, 0, 0, null, List.of(), List.of(), 1, now, now,
                AUTHOR, AUTHOR, null, null, null, null, 0, List.of(), null);
    }

    private static List<CardComment> comments(String text) {
        return List.of(new CardComment(UUID.randomUUID(), UUID.randomUUID(), AUTHOR, text, Instant.EPOCH, null));
    }

    private static void approve(ActorKind actor, List<HoldoutCheck> checks, String comment) {
        HoldoutContract.require(actor, card(Status.REVIEW, Executor.AI, Category.FEATURE), Status.DEPLOY, checks,
                () -> comments(comment));
    }

    private static String table(String h1, String h2) {
        return "Holdout checks:\n| check | verdict | evidence |\n|---|---|---|\n| H1 | " + h1 + " | ran |\n| h2 | **"
                + h2 + "** | ran |\n";
    }

    @Test
    void aCompleteAnswerPasses() {
        assertThatCode(() -> approve(ActorKind.AGENT, CHECKS, table("pass", "not verified")))
                .doesNotThrowAnyException();
    }

    @Test
    void aMissingRowIsRefusedAndNamed() {
        String one = "Holdout checks:\n| check | verdict | evidence |\n|---|---|---|\n| H1 | pass | ok |\n";
        assertThatThrownBy(() -> approve(ActorKind.AGENT, CHECKS, one))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo("contract_unmet"))
                .hasMessageContaining("Unanswered: H2");
    }

    @Test
    void noCommentIsRefused() {
        assertThatThrownBy(() -> approve(ActorKind.AGENT, CHECKS, "Looks good."))
                .hasMessageContaining("Unanswered: H1, H2");
    }

    @Test
    void aFailRowIsASendBackNotAnApproval() {
        assertThatThrownBy(() -> approve(ActorKind.AGENT, CHECKS, table("pass", "fail")))
                .isInstanceOfSatisfying(OfficiumException.class,
                        ex -> assertThat(ex.code()).isEqualTo(HoldoutContract.FAILED))
                .hasMessageContaining("H2");
    }

    @Test
    void whatDoesNotApplyIsNeverRefused() {
        assertThatCode(() -> approve(ActorKind.PERSON, CHECKS, "no table")).doesNotThrowAnyException();
        assertThatCode(() -> approve(ActorKind.AGENT, List.of(), "no table")).doesNotThrowAnyException();
        assertThatCode(
                () -> HoldoutContract.require(ActorKind.AGENT, card(Status.REVIEW, Executor.HUMAN, Category.FEATURE),
                        Status.DEPLOY, CHECKS, () -> comments("x")))
                .doesNotThrowAnyException();
        assertThatCode(() -> HoldoutContract.require(ActorKind.AGENT, card(Status.DOING, Executor.AI, Category.FEATURE),
                Status.REVIEW, CHECKS, () -> comments("x"))).doesNotThrowAnyException();
    }
}
