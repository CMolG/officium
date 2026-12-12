package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardTimeEntry;
import com.javadaba.contexts.officium.domain.ModelPrices;
import com.javadaba.contexts.officium.domain.QuotaReading;
import com.javadaba.contexts.officium.domain.QuotaShare;
import com.javadaba.contexts.officium.domain.SessionOverhead;
import com.javadaba.contexts.officium.domain.ports.QuotaReadingRepository;
import com.javadaba.contexts.officium.domain.ports.SessionOverheadRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.TreeMap;
import java.util.UUID;

/**
 * card://JAVA-1845: what a period's delivered cards cost in plan quota. Each account's readings are laid on the work
 * of that account that overlapped them ({@link QuotaShare}); a card with no reading in its span says so with
 * {@code read: false} instead of a zero, and the period's unread quota stays in {@code notRead}.
 */
@ApplicationScoped
public class QuotaShareReport {

    private final QuotaReadingRepository readings;
    private final SessionOverheadRepository overhead;

    @Inject
    public QuotaShareReport(QuotaReadingRepository readings, SessionOverheadRepository overhead) {
        this.readings = readings;
        this.overhead = overhead;
    }

    /** Percentage points of each plan window; the 5h window is the one that resets within hours. */
    public record Points(double fiveHour, double sevenDay) {
    }

    /** {@code points} is null for a card no reading covered. */
    public record CardShare(String key, Points points) {
    }

    public record KindShare(String kind, Points points) {
    }

    public record View(List<CardShare> cards, Points meanPerCard, int cardsRead, List<KindShare> byKind,
            Points overhead, Points notRead, Points total) {
    }

    public View of(UUID projectId, Instant start, Instant end, List<CardTimeEntry> time, List<UUID> delivered,
            Map<UUID, Card> byId, ModelPrices prices) {
        List<SessionOverhead> rest = overhead.listByProjectAndRange(projectId, start, end);
        Map<UUID, List<QuotaShare.Item>> items = new HashMap<>();
        for (CardTimeEntry entry : time) {
            Optional<QuotaShare.Item> item = item(entry, prices);
            Optional<UUID> account = accountOf(entry);
            account.ifPresent(id -> item.ifPresent(i -> items.computeIfAbsent(id, k -> new ArrayList<>()).add(i)));
        }
        for (SessionOverhead row : rest) {
            if (row.startedAt() != null && row.endedAt() != null) {
                OptionalDouble value = prices.apiCost(row.model(), row.tokens(),
                        row.startedAt().atZone(ZoneOffset.UTC).toLocalDate());
                items.computeIfAbsent(row.accountId(), a -> new ArrayList<>()).add(new QuotaShare.Item(null,
                        row.sessionKind(), row.startedAt(), row.endedAt(), value.orElse(0)));
            }
        }
        Map<UUID, QuotaShare.Share> byCard = new HashMap<>();
        Map<String, QuotaShare.Share> byKind = new TreeMap<>();
        double[] sums = new double[8];
        for (Map.Entry<UUID, List<QuotaShare.Item>> account : items.entrySet()) {
            List<QuotaReading> given = readings.listByAccountAndRange(account.getKey(), start, end);
            QuotaShare.Result result = QuotaShare.of(given, account.getValue());
            result.byCard().forEach((card, share) -> byCard.merge(card, share, QuotaShare.Share::plus));
            result.byKind().forEach((kind, share) -> byKind.merge(kind, share, QuotaShare.Share::plus));
            add(sums, 0, result.overhead());
            add(sums, 2, result.notRead());
            add(sums, 4, result.total());
        }
        List<CardShare> cards = delivered.stream().filter(byId::containsKey)
                .map(id -> new CardShare(byId.get(id).key(), points(byCard.get(id)))).toList();
        List<CardShare> read = cards.stream().filter(c -> c.points() != null).toList();
        Points mean = read.isEmpty()
                ? null
                : new Points(
                        round(read.stream().mapToDouble(c -> c.points().fiveHour()).average().orElse(0)),
                        round(read.stream().mapToDouble(c -> c.points().sevenDay()).average().orElse(0)));
        return new View(cards, mean, read.size(),
                byKind.entrySet().stream().map(e -> new KindShare(e.getKey(), points(e.getValue()))).toList(),
                new Points(round(sums[0]), round(sums[1])), new Points(round(sums[2]), round(sums[3])),
                new Points(round(sums[4]), round(sums[5])));
    }

    /** A session's entries carry the account in their session reference ({@code <account>:<session>}). */
    private static Optional<UUID> accountOf(CardTimeEntry entry) {
        if (entry.accountId() != null) {
            return Optional.of(entry.accountId());
        }
        String ref = entry.sessionRef();
        int colon = ref == null ? -1 : ref.indexOf(':');
        try {
            return colon < 0 ? Optional.empty() : Optional.of(UUID.fromString(ref.substring(0, colon)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static Optional<QuotaShare.Item> item(CardTimeEntry entry, ModelPrices prices) {
        if (entry.startedAt() == null || entry.endedAt() == null || entry.tokens() == null) {
            return Optional.empty();
        }
        double value = prices.apiCost(entry.model(), entry.tokens(), entry.date()).orElse(0);
        return Optional.of(new QuotaShare.Item(entry.cardId(), entry.sessionKind(), entry.startedAt(),
                entry.endedAt(), value));
    }

    private static Points points(QuotaShare.Share share) {
        return share == null ? null : new Points(round(share.fiveHour()), round(share.sevenDay()));
    }

    private static void add(double[] sums, int at, QuotaShare.Share share) {
        sums[at] += share.fiveHour();
        sums[at + 1] += share.sevenDay();
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
