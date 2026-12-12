package com.javadaba.contexts.officium.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CardTraceTest {

    private static final UUID PROJECT = UUID.randomUUID();
    private static final UUID CARD = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-11-01T10:00:00Z");
    private static final ModelPrices NO_PRICES = new ModelPrices(List.of());

    private final CardTrace.Facts card = new CardTrace.Facts(CARD, "JAVA-7", Category.FEATURE, Priority.HIGH, T0,
            null);

    private PhaseRun run(int minutes, Status from, Status to) {
        return new PhaseRun(UUID.randomUUID(), PROJECT, CARD, T0.plusSeconds(minutes * 60L), ActorKind.AGENT, from,
                to, Category.FEATURE, null, "core-implementer", "claude-sonnet-5-5", "medium");
    }

    private CardTimeEntry session(int startMinute, int endMinute) {
        return new CardTimeEntry(UUID.randomUUID(), CARD, LocalDate.of(2026, 11, 1), 0.1, "agent", null, null, T0,
                TimeSource.AGENT_SESSION, TimeConcept.WORK, "claude-sonnet-5-5", "medium",
                new TokenUsage(100, 10, 5, 50), T0.plusSeconds(startMinute * 60L), T0.plusSeconds(endMinute * 60L),
                "secret-session-ref", null);
    }

    private List<TelemetrySpan> spans(List<PhaseRun> runs, List<ReviewReturn> returns, List<CardTimeEntry> entries) {
        Set<UUID> ids = runs.stream().map(PhaseRun::id).collect(java.util.stream.Collectors.toSet());
        return CardTrace.spans(card, runs, returns, entries, ids, NO_PRICES);
    }

    @Test
    void ids_are_stable_so_a_resend_carries_the_same_span() {
        List<PhaseRun> runs = List.of(run(10, Status.TODO, Status.DOING));
        assertThat(spans(runs, List.of(), List.of())).isEqualTo(spans(runs, List.of(), List.of()));
        assertThat(TraceIds.traceId(CARD)).hasSize(32).isEqualTo(TraceIds.traceId(CARD));
        assertThat(TraceIds.spanId("x")).hasSize(16);
    }

    @Test
    void a_phase_span_runs_from_the_previous_run_and_hangs_from_the_card() {
        PhaseRun a = run(10, Status.TODO, Status.DOING);
        PhaseRun b = run(40, Status.DOING, Status.REVIEW);
        List<TelemetrySpan> out = spans(List.of(a, b), List.of(), List.of());
        TelemetrySpan second = out.get(1);
        assertThat(second.start()).isEqualTo(a.at());
        assertThat(second.end()).isEqualTo(b.at());
        assertThat(second.name()).isEqualTo("phase doing");
        assertThat(second.parentSpanId()).isEqualTo(TraceIds.spanId("card:" + CARD));
        assertThat(out.get(0).start()).isEqualTo(T0);
    }

    @Test
    void a_send_back_phase_carries_its_reasons() {
        PhaseRun back = run(60, Status.REVIEW, Status.DOING);
        ReviewReturn ret = new ReviewReturn(UUID.randomUUID(), PROJECT, CARD, back.at(),
                new Actor(ActorKind.AGENT, UUID.randomUUID(), "bot", "claude", "my-machine"), "reviewer",
                Status.REVIEW, Status.DOING, List.of(ReviewReturnReason.ACCEPTANCE_UNMET), null);
        TelemetrySpan span = spans(List.of(back), List.of(ret), List.of()).get(0);
        assertThat(span.attributes().get(TelemetryAttributes.SEND_BACK_REASONS)).isEqualTo(List.of("acceptance-unmet"));
    }

    @Test
    void a_session_lands_under_the_phase_holding_its_start() {
        PhaseRun a = run(10, Status.TODO, Status.DOING);
        PhaseRun b = run(40, Status.DOING, Status.REVIEW);
        List<TelemetrySpan> out = spans(List.of(a, b), List.of(), List.of(session(20, 30)));
        TelemetrySpan s = out.stream().filter(x -> x.name().equals("session")).findFirst().orElseThrow();
        assertThat(s.parentSpanId()).isEqualTo(TraceIds.spanId("phase:" + b.id()));
        assertThat(s.attributes()).containsEntry(TelemetryAttributes.INPUT_TOKENS, 100L);
    }

    @Test
    void the_root_appears_only_once_the_card_is_done() {
        assertThat(spans(List.of(run(10, Status.TODO, Status.DOING)), List.of(), List.of()))
                .noneMatch(s -> s.parentSpanId() == null);
        List<TelemetrySpan> done = spans(List.of(run(10, Status.DEPLOY, Status.DONE)), List.of(), List.of());
        TelemetrySpan root = done.stream().filter(s -> s.parentSpanId() == null).findFirst().orElseThrow();
        assertThat(root.attributes()).containsEntry(TelemetryAttributes.CARD_OUTCOME, "done");
        assertThat(root.spanId()).isEqualTo(TraceIds.spanId("card:" + CARD));
    }

    @Test
    void a_second_end_after_a_reopen_gets_its_own_root_id() {
        PhaseRun first = run(10, Status.DEPLOY, Status.DONE);
        PhaseRun second = run(90, Status.DEPLOY, Status.DONE);
        List<TelemetrySpan> roots = spans(List.of(first, second), List.of(), List.of()).stream()
                .filter(s -> s.parentSpanId() == null).toList();
        assertThat(roots).extracting(TelemetrySpan::spanId).doesNotHaveDuplicates().hasSize(2);
    }

    @Test
    void no_span_carries_a_session_reference_or_a_machine() {
        PhaseRun a = run(10, Status.TODO, Status.DOING);
        String all = spans(List.of(a), List.of(), List.of(session(5, 8))).toString();
        assertThat(all).doesNotContain("secret-session-ref").doesNotContain("my-machine");
    }

    @Test
    void a_span_refuses_an_attribute_off_the_allowlist() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new TelemetrySpan("t", "s", null, "n", T0, T0,
                java.util.Map.of("card.title", "x"))).isInstanceOf(IllegalArgumentException.class);
    }
}
