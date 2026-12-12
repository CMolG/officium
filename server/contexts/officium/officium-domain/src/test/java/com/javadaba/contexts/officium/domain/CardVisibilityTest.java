package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Who reads a security card's text, and when the restriction ends (card://JAVA-871). */
class CardVisibilityTest {

    private static final Instant T0 = Instant.parse("2026-11-14T10:00:00Z");

    private static Card card(Category category, Status status) {
        return new Card(UUID.randomUUID(), UUID.randomUUID(), "JAVA-1", 1, "Leak", "Body", null, status,
                RunState.IDLE, Priority.MEDIUM, Executor.AI, category, 0, 0, null, List.of(), List.of(), 1, T0, T0,
                Actor.agent(UUID.randomUUID(), "claude-code"), Actor.agent(UUID.randomUUID(), "claude-code"), null,
                null, null, null, 0, List.of(), null, null, null);
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = "DONE", mode = EnumSource.Mode.EXCLUDE)
    void aSecurityCardIsRestrictedUntilItIsDone(Status status) {
        assertThat(CardVisibility.restricted(card(Category.SECURITY, status), null)).isTrue();
    }

    @Test
    void aDoneSecurityCardIsOpen() {
        assertThat(CardVisibility.restricted(card(Category.SECURITY, Status.DONE), null)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Status.class)
    void aCardOfAnyOtherCategoryIsNeverRestricted(Status status) {
        assertThat(CardVisibility.restricted(card(Category.REFACTOR, status), null)).isFalse();
    }

    @Test
    void theOwnersLiftOpensARestrictedCard() {
        assertThat(CardVisibility.restricted(card(Category.SECURITY, Status.DOING), T0)).isFalse();
    }

    @Test
    void aRejectedSecurityCardStaysRestricted() {
        assertThat(CardVisibility.restricted(card(Category.SECURITY, Status.REJECTED), null)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "VIEWER", mode = EnumSource.Mode.EXCLUDE)
    void ownersAndEditorsReadARestrictedCard(Role role) {
        Card card = card(Category.SECURITY, Status.TODO);
        assertThat(CardVisibility.readableBy(card, null, role)).isTrue();
        assertThat(CardVisibility.levelFor(card, null, role)).isEqualTo(CardVisibility.Level.RESTRICTED);
    }

    @Test
    void aViewerSeesItRedacted() {
        Card card = card(Category.SECURITY, Status.TODO);
        assertThat(CardVisibility.readableBy(card, null, Role.VIEWER)).isFalse();
        assertThat(CardVisibility.levelFor(card, null, Role.VIEWER)).isEqualTo(CardVisibility.Level.REDACTED);
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void everyoneReadsAnOpenCard(Role role) {
        Card card = card(Category.SECURITY, Status.DONE);
        assertThat(CardVisibility.readableBy(card, null, role)).isTrue();
        assertThat(CardVisibility.levelFor(card, null, role)).isEqualTo(CardVisibility.Level.OPEN);
    }
}
