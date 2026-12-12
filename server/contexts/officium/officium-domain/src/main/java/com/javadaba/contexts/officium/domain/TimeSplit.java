package com.javadaba.contexts.officium.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * How a span of imputed time becomes entries (JAVA-245, contract §8.4): one per UTC day and per
 * concept, so a day's total never carries another day's work and refinement is never counted as
 * work. Pure: the services hand it the span and when the card sat in {@link Status#REFINE}.
 */
public final class TimeSplit {

    private TimeSplit() {
    }

    /** {@code [start, end)}; a null {@code start} reaches back before the card existed, a null
     *  {@code end} is still open. */
    public record Interval(Instant start, Instant end) {

        boolean contains(Instant at) {
            return (start == null || !at.isBefore(start)) && (end == null || at.isBefore(end));
        }
    }

    /** The status the card sat in over {@code [start, end)}; a null status is a stretch whose column cannot be told. */
    public record PhaseInterval(Status phase, Instant start, Instant end) {

        boolean contains(Instant at) {
            return (start == null || !at.isBefore(start)) && (end == null || at.isBefore(end));
        }
    }

    public record Piece(LocalDate date, TimeConcept concept, Instant start, Instant end, Status phase) {

        public Piece(LocalDate date, TimeConcept concept, Instant start, Instant end) {
            this(date, concept, start, end, null);
        }

        public double hours() {
            return Duration.between(start, end).toMillis() / 3_600_000.0;
        }
    }

    /**
     * When the card sat in refine, read from its moves. The activity log records where a move went,
     * not where it came from, so the status before the first move is inferred: a card whose first
     * move is to To do was being refined (that is the step out of refine), any other first move
     * leaves from a working column, and a card that never moved has always been where it is. Time an
     * agent spent before the card existed went into writing it, so a card born in refine was being
     * refined since before its creation.
     */
    public static List<Interval> refineIntervals(List<DeliveryFlow.Move> moves, Status current) {
        List<DeliveryFlow.Move> sorted = moves.stream().sorted(Comparator.comparing(DeliveryFlow.Move::at)).toList();
        Status status = sorted.isEmpty() ? current : sorted.get(0).to() == Status.TODO ? Status.REFINE : Status.TODO;
        Instant since = null;
        List<Interval> result = new ArrayList<>();
        for (DeliveryFlow.Move move : sorted) {
            if (status == Status.REFINE && move.to() != Status.REFINE) {
                result.add(new Interval(since, move.at()));
            } else if (status != Status.REFINE && move.to() == Status.REFINE) {
                since = move.at();
            }
            status = move.to();
        }
        if (status == Status.REFINE) {
            result.add(new Interval(since, null));
        }
        return result;
    }

    /**
     * The card's status over time (card://JAVA-1845), read from its moves like {@link #refineIntervals}: the status
     * before the first move is inferred from where that move went (To do leaves refine, Doing leaves To do, any
     * other leaves a column nobody recorded, so its stretch has no phase). A card that never moved has always been
     * where it is.
     */
    public static List<PhaseInterval> phaseIntervals(List<DeliveryFlow.Move> moves, Status current) {
        List<DeliveryFlow.Move> sorted = moves.stream().sorted(Comparator.comparing(DeliveryFlow.Move::at)).toList();
        if (sorted.isEmpty()) {
            return List.of(new PhaseInterval(current, null, null));
        }
        Status status = switch (sorted.get(0).to()) {
            case TODO -> Status.REFINE;
            case DOING -> Status.TODO;
            default -> null;
        };
        Instant since = null;
        List<PhaseInterval> result = new ArrayList<>();
        for (DeliveryFlow.Move move : sorted) {
            if (move.to() != status) {
                result.add(new PhaseInterval(status, since, move.at()));
                since = move.at();
                status = move.to();
            }
        }
        result.add(new PhaseInterval(status, since, null));
        return result;
    }

    /** {@code [start, end)} cut at every UTC midnight and every refine boundary inside it. A span with
     *  no length is one piece of zero hours: its tokens still need an entry to live on. */
    public static List<Piece> pieces(Instant start, Instant end, List<Interval> refine) {
        return pieces(start, end, refine, null);
    }

    /** As above, but a non-null {@code fixed} concept (a test span, JAVA-983) takes every piece and only UTC
     *  midnights cut. */
    public static List<Piece> pieces(Instant start, Instant end, List<Interval> refine, TimeConcept fixed) {
        return pieces(start, end, refine, fixed, List.of());
    }

    /** As above, and every phase boundary inside the span cuts too; each piece names the status it fell in. */
    public static List<Piece> pieces(Instant start, Instant end, List<Interval> refine, TimeConcept fixed,
            List<PhaseInterval> phases) {
        List<Interval> boundaries = fixed == null ? refine : List.of();
        if (!end.isAfter(start)) {
            return List.of(new Piece(dateOf(start), fixed != null ? fixed : conceptAt(start, refine), start, start,
                    phaseAt(start, phases)));
        }
        TreeSet<Instant> cuts = new TreeSet<>(List.of(start, end));
        for (LocalDate day = dateOf(start).plusDays(1); day.atStartOfDay(ZoneOffset.UTC).toInstant()
                .isBefore(end); day = day.plusDays(1)) {
            cuts.add(day.atStartOfDay(ZoneOffset.UTC).toInstant());
        }
        for (Interval interval : boundaries) {
            for (Instant edge : new Instant[]{interval.start(), interval.end()}) {
                if (edge != null && edge.isAfter(start) && edge.isBefore(end)) {
                    cuts.add(edge);
                }
            }
        }
        for (PhaseInterval interval : phases) {
            for (Instant edge : new Instant[]{interval.start(), interval.end()}) {
                if (edge != null && edge.isAfter(start) && edge.isBefore(end)) {
                    cuts.add(edge);
                }
            }
        }
        List<Piece> result = new ArrayList<>();
        Instant from = null;
        for (Instant cut : cuts) {
            if (from != null) {
                Piece piece = new Piece(dateOf(from), fixed != null ? fixed : conceptAt(from, refine), from, cut,
                        phaseAt(from, phases));
                Piece last = result.isEmpty() ? null : result.get(result.size() - 1);
                if (last != null && last.date().equals(piece.date()) && last.concept() == piece.concept()
                        && last.phase() == piece.phase()) {
                    result.set(result.size() - 1, new Piece(last.date(), last.concept(), last.start(), cut,
                            last.phase()));
                } else {
                    result.add(piece);
                }
            }
            from = cut;
        }
        return result;
    }

    /** {@code total} spread over the pieces by their length; the last one takes what rounding left, so
     *  the parts add up to the whole. */
    public static List<TokenUsage> apportion(TokenUsage total, List<Piece> pieces) {
        long whole = pieces.stream().mapToLong(p -> Duration.between(p.start(), p.end()).toMillis()).sum();
        List<TokenUsage> result = new ArrayList<>();
        TokenUsage given = TokenUsage.ZERO;
        for (int i = 0; i < pieces.size(); i++) {
            TokenUsage part;
            if (i == pieces.size() - 1) {
                part = total.minus(given);
            } else {
                Piece piece = pieces.get(i);
                part = whole == 0
                        ? TokenUsage.ZERO
                        : total.scaled(Duration.between(piece.start(), piece.end()).toMillis() / (double) whole);
            }
            given = given.plus(part);
            result.add(part);
        }
        return result;
    }

    private static Status phaseAt(Instant at, List<PhaseInterval> phases) {
        return phases.stream().filter(i -> i.contains(at)).findFirst().map(PhaseInterval::phase).orElse(null);
    }

    private static TimeConcept conceptAt(Instant at, List<Interval> refine) {
        return refine.stream().anyMatch(i -> i.contains(at)) ? TimeConcept.REFINE : TimeConcept.WORK;
    }

    private static LocalDate dateOf(Instant at) {
        return at.atZone(ZoneOffset.UTC).toLocalDate();
    }
}
