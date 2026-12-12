package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ProductProgressTest {
    private static final UUID PROJECT = new UUID(0, 1);
    private static final Actor AGENT = Actor.agent(PROJECT, "Builder");
    private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant END = START.plusSeconds(86400);

    @Test
    void countsOnlyWorkStillDoneByItsLastArrivalIgnoringReordersAndEpics() {
        var feature = card(1, Category.FEATURE, Status.DONE);
        var moves = List.of(new DeliveryFlow.Move(feature.id(), Status.DONE, END, AGENT),
                new DeliveryFlow.Move(feature.id(), Status.DONE, START, AGENT));
        var dates = DeliveryFlow.lastArrivals(moves);
        dates.put(id(2), END);
        dates.put(id(3), START.minusSeconds(1));
        dates.put(id(4), START);
        dates.put(id(5), START);
        dates.put(id(6), START);
        var result = progress(List.of(feature, card(2, Category.BUG, Status.DONE), card(3, null, Status.DONE),
                card(4, Category.EPIC, Status.DONE), card(5, Category.FEATURE, Status.REVIEW),
                card(6, Category.HOTFIX, Status.DEPLOY), card(7, Category.USER_STORY, Status.DONE)),
                dates, Map.of(), List.of());

        assertThat(result.features()).isOne();
        assertThat(result.other() + result.fixes() + result.improvements()).isZero();
        assertThat(result.grossTokens()).isNull();
        assertThat(result.freshAndOutput()).isNull();
    }

    @Test
    void separatesProductGoalsFromFixesAndCountsAnOverlappingGoalOnlyOnceForCoverage() {
        var result = progress(List.of(card(1, Category.USER_STORY, Status.DONE, "goal-revenue", "goal-visibility"),
                card(2, Category.ENHANCEMENT, Status.DONE), card(3, Category.REGRESSION, Status.DONE, "goal-revenue"),
                card(4, null, Status.DONE), card(5, Category.BUG, Status.DONE), card(6, Category.HOTFIX, Status.DONE)),
                Map.of(id(1), START, id(2), START, id(3), START, id(4), START, id(5), START, id(6), START),
                Map.of(id(1), new TokenUsage(100, 400, 8, 20), id(3), new TokenUsage(700, 0, 0, 0)), List.of());

        assertThat(result.features()).isOne();
        assertThat(result.improvements()).isOne();
        assertThat(result.fixes()).isEqualTo(3);
        assertThat(result.other()).isOne();
        assertThat(result.revenue()).isOne();
        assertThat(result.visibility()).isOne();
        assertThat(result.unassigned()).isOne();
        assertThat(result.covered()).isOne();
        assertThat(result.grossTokens()).isEqualTo(520L);
        assertThat(result.freshAndOutput()).isEqualTo(120L);
    }

    @Test
    void countsLaterDefectsSeparatelyFromTheNumberOfAffectedProductCards() {
        var result = progress(List.of(card(1, Category.FEATURE, Status.DONE), card(2, Category.BUG, Status.DONE)),
                Map.of(id(1), START, id(2), START), Map.of(), List.of(defect(1, 3), defect(1, 4), defect(2, 5)));
        assertThat(result.defects()).isEqualTo(2);
        assertThat(result.withRegressions()).isOne();
    }

    @Test
    void anImprovementThatRepairsAnEarlierDeliveryIsAFix() {
        String linked = "Caused by: JAVA-5\nEscaped in: review\nQuality dimension: functional\nViolated rules: none";
        var result = progress(List.of(described(1, Category.ENHANCEMENT, Status.DONE, linked, "goal-revenue"),
                described(2, Category.REFACTOR, Status.DONE, "Caused by: legacy"),
                card(3, Category.REFACTOR, Status.DONE)),
                Map.of(id(1), START, id(2), START, id(3), START), Map.of(id(1), new TokenUsage(100, 0, 0, 0)),
                List.of(defect(5, 1)));
        assertThat(result.fixes()).isEqualTo(2);
        assertThat(result.improvements() + result.revenue() + result.covered()).isZero();
        assertThat(result.other()).isOne();
    }

    private static ProductProgress progress(List<Card> cards, Map<UUID, Instant> dates,
            Map<UUID, TokenUsage> tokens, List<EscapedDefect> defects) {
        return ProductProgress.of(cards.stream().collect(Collectors.toMap(Card::id, Function.identity())),
                dates, tokens, defects, START, END);
    }

    private static EscapedDefect defect(int origin, int fix) {
        return new EscapedDefect(id(fix + 20), PROJECT, id(origin), id(fix), "JAVA-" + fix, END.plusSeconds(5),
                AGENT, EscapedPhase.REVIEW, QualityDimension.FUNCTIONAL, List.of());
    }

    private static UUID id(int number) {
        return new UUID(1, number);
    }

    private static Card card(int number, Category category, Status status, String... tags) {
        return described(number, category, status, null, tags);
    }

    private static Card described(int number, Category category, Status status, String description, String... tags) {
        return new Card(id(number), PROJECT, "JAVA-" + number, number, "Title", description, null, status,
                RunState.IDLE,
                Priority.MEDIUM, Executor.AI, category, 0, 0, null, List.of(tags), List.of(), 1, START, START,
                AGENT, AGENT, null, null, null, null, 0, List.of(), null);
    }
}
