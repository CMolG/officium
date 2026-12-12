package com.javadaba.contexts.officium.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Builds the spans of one card's trace (card://JAVA-2160, decision 3): a phase span per phase run, a session span
 * per agent time entry under the phase that holds its start, and a root span once the card is done or rejected.
 * Pure: the caller reads the facts and sends the spans.
 */
public final class CardTrace {

    private static final Duration SEND_BACK_MATCH = Duration.ofSeconds(2);

    private CardTrace() {
    }

    /** The card's facts a trace carries; never its title, description, plan or comments. */
    public record Facts(UUID cardId, String key, Category category, Priority priority, Instant createdAt,
            CardRejection rejection) {
    }

    /**
     * @param allRuns every phase run of the card
     * @param exportRunIds the runs whose spans this call emits (the rest only place their neighbours)
     */
    public static List<TelemetrySpan> spans(Facts card, List<PhaseRun> allRuns, List<ReviewReturn> returns,
            List<CardTimeEntry> entries, Set<UUID> exportRunIds, ModelPrices prices) {
        String traceId = TraceIds.traceId(card.cardId());
        String rootId = TraceIds.spanId("card:" + card.cardId());
        List<PhaseRun> runs = allRuns.stream().sorted(Comparator.comparing(PhaseRun::at)).toList();
        List<TelemetrySpan> spans = new ArrayList<>();
        Instant previous = card.createdAt();
        boolean first = true;
        boolean ended = false;
        for (PhaseRun run : runs) {
            if (exportRunIds.contains(run.id())) {
                String phaseId = TraceIds.spanId("phase:" + run.id());
                spans.add(phase(traceId, rootId, phaseId, card, run, previous, returns));
                for (CardTimeEntry entry : entries) {
                    if (inWindow(entry, previous, run.at(), first)) {
                        spans.add(session(traceId, phaseId, entry, prices));
                    }
                }
                if (isEnd(run)) {
                    spans.add(root(traceId, rootId, ended ? run.id() : null, card, run));
                }
            }
            ended |= isEnd(run);
            previous = run.at();
            first = false;
        }
        return spans;
    }

    private static boolean isEnd(PhaseRun run) {
        return run.to() == Status.DONE || run.to() == Status.REJECTED;
    }

    private static boolean inWindow(CardTimeEntry entry, Instant start, Instant end, boolean first) {
        boolean agent = entry.source() == TimeSource.AGENT_SESSION || entry.source() == TimeSource.AGENT_RUN;
        Instant at = entry.startedAt();
        return agent && at != null && !at.isAfter(end) && (first || at.isAfter(start));
    }

    private static TelemetrySpan root(String traceId, String rootId, UUID secondEndRun, Facts card, PhaseRun run) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put(TelemetryAttributes.CARD_KEY, card.key());
        put(a, TelemetryAttributes.CARD_CATEGORY, card.category() == null ? null : card.category().wire());
        put(a, TelemetryAttributes.CARD_PRIORITY, card.priority() == null ? null : card.priority().wire());
        a.put(TelemetryAttributes.CARD_OUTCOME, run.to().wire());
        if (run.to() == Status.REJECTED && card.rejection() != null) {
            a.put(TelemetryAttributes.REJECTION_REASON, card.rejection().reason().wire());
        }
        String id = secondEndRun == null ? rootId : TraceIds.spanId("card:" + card.cardId() + ":" + secondEndRun);
        return new TelemetrySpan(traceId, id, null, "card " + card.key(), card.createdAt(), run.at(), a);
    }

    private static TelemetrySpan phase(String traceId, String rootId, String phaseId, Facts card, PhaseRun run,
            Instant start, List<ReviewReturn> returns) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put(TelemetryAttributes.CARD_KEY, card.key());
        a.put(TelemetryAttributes.PHASE, run.from().wire());
        a.put(TelemetryAttributes.PHASE_NEXT, run.to().wire());
        put(a, TelemetryAttributes.ROLE, run.role());
        put(a, TelemetryAttributes.MODEL, run.model());
        put(a, TelemetryAttributes.EFFORT, run.effort());
        put(a, TelemetryAttributes.WORK_PROFILE, run.profileId());
        a.put(TelemetryAttributes.ACTOR_KIND, run.actorKind().name().toLowerCase(java.util.Locale.ROOT));
        List<String> reasons = returns.stream()
                .filter(r -> r.cardId().equals(run.cardId()) && r.from() == run.from() && r.to() == run.to()
                        && Duration.between(r.at(), run.at()).abs().compareTo(SEND_BACK_MATCH) <= 0)
                .flatMap(r -> r.reasons().stream()).map(ReviewReturnReason::wire).distinct().toList();
        if (!reasons.isEmpty()) {
            a.put(TelemetryAttributes.SEND_BACK_REASONS, reasons);
        }
        return new TelemetrySpan(traceId, phaseId, rootId, "phase " + run.from().wire(), start, run.at(), a);
    }

    private static TelemetrySpan session(String traceId, String phaseId, CardTimeEntry entry, ModelPrices prices) {
        Map<String, Object> a = new LinkedHashMap<>();
        put(a, TelemetryAttributes.MODEL, entry.model());
        put(a, TelemetryAttributes.EFFORT, entry.effort());
        put(a, TelemetryAttributes.SUBAGENT, entry.subagent());
        a.put(TelemetryAttributes.SOURCE, entry.source().wire());
        if (entry.attended() != null) {
            a.put(TelemetryAttributes.ATTENDED, entry.attended());
        }
        TokenUsage t = entry.tokens();
        if (t != null && !t.isZero()) {
            a.put(TelemetryAttributes.INPUT_TOKENS, t.tokensIn());
            a.put(TelemetryAttributes.OUTPUT_TOKENS, t.tokensOut());
            a.put(TelemetryAttributes.CACHED_TOKENS, t.cachedTokensIn());
            a.put(TelemetryAttributes.REASONING_TOKENS, t.reasoningTokens());
            a.put(TelemetryAttributes.CACHE_WRITE_5M, t.cacheWrite5mTokens());
            a.put(TelemetryAttributes.CACHE_WRITE_1H, t.cacheWrite1hTokens());
            Double usd = UsageCost.of(List.of(entry), prices).usdOrNull();
            if (usd != null) {
                a.put(TelemetryAttributes.COST_USD, usd);
            }
        }
        String name = entry.source() == TimeSource.AGENT_RUN ? "subagent" : "session";
        return new TelemetrySpan(traceId, TraceIds.spanId("entry:" + entry.id()), phaseId, name, entry.startedAt(),
                entry.endedAt() == null ? entry.startedAt() : entry.endedAt(), a);
    }

    private static void put(Map<String, Object> attributes, String key, String value) {
        if (value != null && !value.isBlank()) {
            attributes.put(key, value);
        }
    }
}
