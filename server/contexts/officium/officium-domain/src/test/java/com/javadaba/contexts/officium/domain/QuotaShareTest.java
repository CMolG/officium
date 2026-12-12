package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** card://JAVA-1845: the account's quota increments are apportioned to the sessions that ran, and add up. */
class QuotaShareTest {

    private static final Instant T0 = Instant.parse("2026-11-14T10:00:00Z");
    private static final Instant RESET = Instant.parse("2026-11-14T15:00:00Z");
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    private static Instant min(int minutes) {
        return T0.plusSeconds(minutes * 60L);
    }

    private static QuotaReading reading(int minute, double fiveHour, Instant resets) {
        return new QuotaReading(min(minute), fiveHour, resets, 10.0 + fiveHour / 10, RESET.plusSeconds(86400));
    }

    @Test
    void twoConcurrentSessionsShareAnIncrementByTheirValue() {
        List<QuotaReading> readings = List.of(reading(0, 10, RESET), reading(60, 16, RESET));
        List<QuotaShare.Item> items = List.of(new QuotaShare.Item(A, "loop", min(0), min(60), 30),
                new QuotaShare.Item(B, "interactive", min(0), min(60), 10));

        QuotaShare.Result result = QuotaShare.of(readings, items);

        assertThat(result.byCard().get(A).fiveHour()).isCloseTo(4.5, within(1e-9));
        assertThat(result.byCard().get(B).fiveHour()).isCloseTo(1.5, within(1e-9));
        assertThat(result.byKind().get("loop").fiveHour()).isCloseTo(4.5, within(1e-9));
        assertThat(result.total().fiveHour()).isCloseTo(6.0, within(1e-9));
        assertThat(result.notRead().fiveHour()).isZero();
    }

    @Test
    void aResetInsideTheSpanGoesToNotReadAndTheTotalStillAddsUp() {
        Instant nextWindow = RESET.plusSeconds(5 * 3600);
        List<QuotaReading> readings = List.of(reading(0, 80, RESET), reading(30, 90, RESET),
                reading(60, 4, nextWindow));
        List<QuotaShare.Item> items = List.of(new QuotaShare.Item(A, "loop", min(0), min(60), 20));

        QuotaShare.Result result = QuotaShare.of(readings, items);

        assertThat(result.byCard().get(A).fiveHour()).isCloseTo(10.0, within(1e-9));
        assertThat(result.notRead().fiveHour()).isCloseTo(4.0, within(1e-9));
        double parts = result.byCard().values().stream().mapToDouble(QuotaShare.Share::fiveHour).sum()
                + result.overhead().fiveHour() + result.notRead().fiveHour();
        assertThat(parts).isCloseTo(result.total().fiveHour(), within(1e-9));
    }

    @Test
    void anIncrementNobodyRanDuringIsNotRead() {
        List<QuotaReading> readings = List.of(reading(0, 10, RESET), reading(60, 13, RESET));

        QuotaShare.Result result = QuotaShare.of(readings, List.of());

        assertThat(result.byCard()).isEmpty();
        assertThat(result.notRead().fiveHour()).isCloseTo(3.0, within(1e-9));
    }

    @Test
    void aSessionWithNoReadingsGetsNothing() {
        QuotaShare.Result result = QuotaShare.of(List.of(),
                List.of(new QuotaShare.Item(A, null, min(0), min(10), 5)));

        assertThat(result.byCard()).isEmpty();
        assertThat(result.total().fiveHour()).isZero();
    }

    @Test
    void aCardlessSessionIsOverheadAndAnUnknownKindIsNamedSo() {
        List<QuotaReading> readings = List.of(reading(0, 10, RESET), reading(30, 12, RESET));

        QuotaShare.Result result = QuotaShare.of(readings,
                List.of(new QuotaShare.Item(null, null, min(0), min(30), 5)));

        assertThat(result.overhead().fiveHour()).isCloseTo(2.0, within(1e-9));
        assertThat(result.byKind()).containsOnlyKeys(QuotaShare.UNKNOWN_KIND);
    }
}
