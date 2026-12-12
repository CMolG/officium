package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.application.backlog.RestrictedCardFilter;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.EscapedDefect;
import com.javadaba.contexts.officium.domain.PriorFailures;
import com.javadaba.contexts.officium.domain.QualityRule;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.EscapedDefectRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** A projection of the current, readable evidence. No second copy to invalidate after an edit or a restriction. */
final class PriorKnowledge {
    private static final Pattern PLAN_LINE = Pattern.compile(
            "(?i)^\\h*(?:[-*]\\h+)?(?:\\*\\*)?(Decided by|Decision|Guard):(?:\\*\\*)?(.+)$");
    private static final Pattern BULLET_GUARD = Pattern.compile("(?i)^\\h*[-*]\\h+(.+?\\h+Guard:\\h*\\S.*)$");
    private static final int QUOTE_LIMIT = 240;

    private final CardRepository cards;
    private final RestrictedCardFilter readable;
    private final EscapedDefectRepository defects;

    PriorKnowledge(CardRepository cards, RestrictedCardFilter readable, EscapedDefectRepository defects) {
        this.cards = cards;
        this.readable = readable;
        this.defects = defects;
    }

    record Result(Set<String> readableKeys, Map<UUID, Map<String, Object>> corrections,
            List<Map<String, Object>> knowledge, boolean truncated) {
    }

    Result read(UUID project, Role role, PriorFailures failures, Set<String> recall, int limit) {
        Set<String> keys = new LinkedHashSet<>(recall);
        Set<String> origins = new LinkedHashSet<>(recall);
        Set<UUID> recent = new LinkedHashSet<>();
        for (var item : failures.items()) {
            var failure = item.failure();
            keys.add(failure.cardKey());
            if (failure.kind() == PriorFailures.Failure.Kind.ESCAPED_DEFECT) {
                origins.add(failure.cardKey());
                recent.add(failure.id());
            }
        }
        var visible = visible(project, role, keys.isEmpty() ? List.of() : cards.idsByKeys(project, keys).values());
        Map<String, Card> byKey = visible.values().stream().collect(Collectors.toMap(Card::key, c -> c));
        var ids = visible.values().stream().filter(c -> origins.contains(c.key())).map(Card::id).toList();
        var history = ids.isEmpty() ? Map.<UUID, List<EscapedDefect>>of() : defects.listByOrigins(ids);
        var selected = new ArrayList<EscapedDefect>();
        var archive = new ArrayList<EscapedDefect>();
        for (var group : history.values()) {
            for (var d : group) {
                Card origin = visible.get(d.originCardId());
                if (origin == null || !project.equals(d.projectId()))
                    continue;
                if (recent.contains(d.id()))
                    selected.add(d);
                else if (recall.contains(origin.key()))
                    archive.add(d);
            }
        }
        var fixes = visible(project, role, selected.stream().map(EscapedDefect::correctiveCardId).distinct().toList());
        Map<UUID, Map<String, Object>> corrections = new LinkedHashMap<>();
        List<Map<String, Object>> knowledge = new ArrayList<>();
        for (String key : recall) {
            addPlanEvidence(byKey.get(key), knowledge, limit);
        }
        // Filter before counting. A hidden or deleted fix cannot consume a slot or set the truncation flag.
        archive.sort(Comparator.comparing(EscapedDefect::at).reversed().thenComparing(EscapedDefect::id));
        appendEvidence(selected, fixes, visible, recall, corrections, knowledge, limit);
        for (int from = 0; from < archive.size() && knowledge.size() <= limit; from += 32) {
            var batch = archive.subList(from, Math.min(from + 32, archive.size()));
            var readableFixes = visible(project, role,
                    batch.stream().map(EscapedDefect::correctiveCardId).distinct().toList());
            appendEvidence(batch, readableFixes, visible, recall, null, knowledge, limit);
        }
        return new Result(byKey.keySet(), corrections,
                recall.isEmpty() ? null : knowledge.stream().limit(limit).toList(), knowledge.size() > limit);
    }

    private static void appendEvidence(List<EscapedDefect> selected, Map<UUID, Card> fixes, Map<UUID, Card> visible,
            Set<String> recall, Map<UUID, Map<String, Object>> corrections, List<Map<String, Object>> knowledge,
            int limit) {
        for (EscapedDefect defect : selected) {
            Card fix = fixes.get(defect.correctiveCardId());
            if (fix == null)
                continue;
            var evidence = Map.<String, Object>of("correctiveKey", fix.key(), "correctiveStatus", fix.status().wire(),
                    "correctiveVersion", fix.version(), "quote", clip(fix.title()));
            if (corrections != null) {
                corrections.put(defect.id(), evidence);
            } else if (knowledge.size() <= limit) {
                var row = new LinkedHashMap<>(evidence);
                row.put("type", "escapedDefect");
                row.put("card", visible.get(defect.originCardId()).key());
                row.put("defectId", defect.id().toString());
                row.put("at", defect.at().toString());
                row.put("escapedIn", defect.escapedIn().wire());
                row.put("ruleViolations", QualityRule.ids(defect.rules()));
                knowledge.add(row);
            }
            if (recall.contains(visible.get(defect.originCardId()).key())) {
                addPlanEvidence(fix, knowledge, limit);
            }
        }
    }

    private static void addPlanEvidence(Card card, List<Map<String, Object>> rows, int limit) {
        if (card == null || card.status() != Status.DONE || card.actionPlan() == null || rows.size() > limit)
            return;
        for (String line : card.actionPlan().split("\\R")) {
            if (rows.size() > limit)
                return;
            var match = PLAN_LINE.matcher(line);
            String type = "guard";
            String quote;
            if (match.matches()) {
                quote = match.group(2).strip();
                if (!match.group(1).equalsIgnoreCase("Guard"))
                    type = "decision";
            } else {
                var bullet = BULLET_GUARD.matcher(line);
                if (!bullet.matches())
                    continue;
                quote = bullet.group(1).strip();
            }
            if (quote.isEmpty() || quote.equals("**"))
                continue;
            var row = Map.<String, Object>of("card", card.key(), "version", card.version(), "type", type,
                    "quote", clip(quote));
            if (!rows.contains(row))
                rows.add(row);
        }
    }

    private Map<UUID, Card> visible(UUID project, Role role, Collection<UUID> ids) {
        if (ids.isEmpty())
            return Map.of();
        return readable.of(role, cards.findByIds(project, ids)).stream()
                .filter(card -> project.equals(card.projectId()) && !card.deleted())
                .collect(Collectors.toMap(Card::id, card -> card));
    }

    private static String clip(String text) {
        return text.codePointCount(0, text.length()) <= QUOTE_LIMIT
                ? text
                : text.substring(0, text.offsetByCodePoints(0, QUOTE_LIMIT - 1)) + "…";
    }
}
