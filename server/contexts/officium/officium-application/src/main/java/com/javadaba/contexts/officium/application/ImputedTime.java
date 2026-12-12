package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardTimeEntry;
import com.javadaba.contexts.officium.domain.DeliveryFlow;
import com.javadaba.contexts.officium.domain.PhaseRun;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.TimeConcept;
import com.javadaba.contexts.officium.domain.TimeSource;
import com.javadaba.contexts.officium.domain.TimeSplit;
import com.javadaba.contexts.officium.domain.TokenUsage;
import com.javadaba.contexts.officium.domain.ports.ActivityRepository;
import com.javadaba.contexts.officium.domain.ports.PhaseRunRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Turns a span an agent spent on a card into time entries (JAVA-245, contract §8.4), the same way
 * whether the span came from a run or from a session its harness reported: one entry per UTC day
 * and per concept, refinement while the card sat in refine, tokens spread by time.
 */
@ApplicationScoped
public class ImputedTime {

    /** A phase run is stamped a moment after the move it records; this much slack still matches them. */
    private static final Duration RUN_SLACK = Duration.ofMinutes(1);

    private final ActivityRepository activity;
    private final PhaseRunRepository phaseRuns;

    public ImputedTime(ActivityRepository activity, PhaseRunRepository phaseRuns) {
        this.activity = activity;
        this.phaseRuns = phaseRuns;
    }

    /** One interval of a card's life in a phase, with the role that ran it when a phase run says so. */
    public record Slice(Status phase, Instant start, Instant end, String role) {
    }

    /** When the card sat in refine, read from its moves. */
    public List<TimeSplit.Interval> refineOf(Card card) {
        return TimeSplit.refineIntervals(movesOf(card), card.status());
    }

    /** The phases the card has been in, each with the role its phase run names (null when none does). */
    public List<Slice> phasesOf(Card card) {
        List<PhaseRun> runs = phaseRuns.listByCards(List.of(card.id()));
        return TimeSplit.phaseIntervals(movesOf(card), card.status()).stream()
                .map(p -> new Slice(p.phase(), p.start(), p.end(), roleOf(runs, p)))
                .toList();
    }

    private List<DeliveryFlow.Move> movesOf(Card card) {
        return activity.listByOperation(card.projectId(), "card.moved").stream()
                .map(DeliveryFlow::moveOf).flatMap(Optional::stream)
                .filter(move -> move.cardId().equals(card.id()))
                .toList();
    }

    private static String roleOf(List<PhaseRun> runs, TimeSplit.PhaseInterval phase) {
        return runs.stream()
                .filter(run -> run.from() == phase.phase() && run.role() != null && phase.end() != null
                        && !run.at().isBefore(phase.end().minus(RUN_SLACK))
                        && !run.at().isAfter(phase.end().plus(RUN_SLACK)))
                .map(PhaseRun::role).reduce((first, last) -> last).orElse(null);
    }

    /** The entries for {@code span}. Hours are rounded to the hundredth; a piece that rounds to nothing
     *  is dropped unless it carries tokens, which then still have an entry to live on. */
    public static List<CardTimeEntry> entries(Span span, List<TimeSplit.Interval> refine, Instant now) {
        return entries(span, refine, List.of(), now);
    }

    /** As above, each piece also named for the delivery phase and the role it fell in. */
    public static List<CardTimeEntry> entries(Span span, List<TimeSplit.Interval> refine, List<Slice> phases,
            Instant now) {
        List<TimeSplit.PhaseInterval> intervals = phases.stream()
                .map(s -> new TimeSplit.PhaseInterval(s.phase(), s.start(), s.end())).toList();
        List<TimeSplit.Piece> pieces = TimeSplit.pieces(span.start(), span.end(), refine, span.concept(), intervals);
        List<TokenUsage> tokens = span.tokens() == null ? null : TimeSplit.apportion(span.tokens(), pieces);
        List<CardTimeEntry> result = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            TimeSplit.Piece piece = pieces.get(i);
            double hours = Math.round(piece.hours() * 100) / 100.0;
            TokenUsage share = tokens == null ? null : tokens.get(i);
            if (hours <= 0 && (share == null || share.isZero() || span.source() != TimeSource.AGENT_SESSION)) {
                continue;
            }
            result.add(new CardTimeEntry(UUID.randomUUID(), span.cardId(), piece.date(), hours, span.who(), null,
                    span.note(), now, span.source(), piece.concept(), span.model(), span.effort(), share, piece.start(),
                    piece.end(),
                    span.sessionRef(), span.subagent()).inPhase(piece.phase() == null ? null : piece.phase().wire(),
                            roleAt(phases, piece)));
        }
        return result;
    }

    private static String roleAt(List<Slice> phases, TimeSplit.Piece piece) {
        return phases.stream()
                .filter(s -> s.phase() == piece.phase() && (s.start() == null || !piece.start().isBefore(s.start()))
                        && (s.end() == null || piece.start().isBefore(s.end())))
                .findFirst().map(Slice::role).orElse(null);
    }

    /** What an agent spent on a card between {@code start} and {@code end}; the session fields are null
     *  for a run. A null {@code concept} is derived from the card's moves. */
    public record Span(UUID cardId, Instant start, Instant end, String who, String note, TimeSource source,
            String model, String effort, TokenUsage tokens, String sessionRef, String subagent, TimeConcept concept) {
    }
}
