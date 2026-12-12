package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What a period's reviews produced (card://JAVA-2844): approvals (the first arrival at deploy or done, not the first
 * arrival at review), approvals per loop agent hour, and the reviews, approvals and send-backs of each round. Also the
 * one definition of a first-time pass, shared by the profile block and the execution points: a card's FIRST review,
 * approved. Pure: the caller loads, this counts.
 */
public record ReviewThroughput(int approvals, double loopAgentHours, Double approvalsPerSlotHour, List<Round> rounds) {

    /** {@code round}: "1", "2" or "3+" (the card's third review and every later one). */
    public record Round(String round, int reviews, int approvals, int sendBacks) {
    }

    private static final String[] ROUNDS = {"1", "2", "3+"};

    /** The ids of the outcomes that are a card's first review; {@code outcomes} must hold each card's whole history. */
    public static Set<UUID> firstReviews(List<ReviewOutcome> outcomes) {
        Set<UUID> first = new HashSet<>();
        Set<UUID> seen = new HashSet<>();
        outcomes.stream().sorted(Comparator.comparing(ReviewOutcome::at)).forEach(outcome -> {
            if (seen.add(outcome.cardId())) {
                first.add(outcome.id());
            }
        });
        return first;
    }

    /**
     * @param outcomes each reviewed card's whole history, so a round is the card's Nth review
     * @param start    the period's first instant, included
     * @param end      the period's end, excluded
     */
    public static ReviewThroughput of(List<ReviewOutcome> outcomes, List<DeliveryFlow.Move> moves,
            List<CardTimeEntry> time, Instant start, Instant end) {
        int approvals = (int) DeliveryFlow.approvals(moves).values().stream()
                .filter(at -> !at.isBefore(start) && at.isBefore(end)).count();
        double hours = time.stream()
                .filter(e -> e.source() == TimeSource.AGENT_SESSION && "loop".equals(e.sessionKind()))
                .mapToDouble(CardTimeEntry::hours).sum();
        int[][] counts = new int[ROUNDS.length][3];
        Map<UUID, Integer> reviewsSoFar = new HashMap<>();
        outcomes.stream().sorted(Comparator.comparing(ReviewOutcome::at)).forEach(outcome -> {
            int round = Math.min(reviewsSoFar.merge(outcome.cardId(), 1, Integer::sum), ROUNDS.length) - 1;
            if (!outcome.at().isBefore(start) && outcome.at().isBefore(end)) {
                counts[round][0]++;
                counts[round][outcome.verdict() == ReviewOutcome.Verdict.APPROVED ? 1 : 2]++;
            }
        });
        List<Round> rounds = new java.util.ArrayList<>();
        for (int i = 0; i < ROUNDS.length; i++) {
            rounds.add(new Round(ROUNDS[i], counts[i][0], counts[i][1], counts[i][2]));
        }
        return new ReviewThroughput(approvals, hours, hours == 0 ? null : Math.round(approvals / hours * 100) / 100.0,
                rounds);
    }
}
