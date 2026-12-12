package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardTrace;
import com.javadaba.contexts.officium.domain.PhaseRun;
import com.javadaba.contexts.officium.domain.TelemetrySettings;
import com.javadaba.contexts.officium.domain.TelemetrySpan;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.CardReviewReturnRepository;
import com.javadaba.contexts.officium.domain.ports.CardTimeEntryRepository;
import com.javadaba.contexts.officium.domain.ports.PhaseRunRepository;
import com.javadaba.contexts.officium.domain.ports.TelemetryExporter;
import com.javadaba.contexts.officium.domain.ports.TelemetrySettingsRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Delivers the settled phase runs of every project that turned trace export on (card://JAVA-2160). A run is settled
 * {@link #SETTLE} after it happened, so its session entries are in. The watermark moves only on a 2xx: a failure
 * re-sends the same window, and deterministic ids make the repeat harmless to the collector.
 */
@ApplicationScoped
public class TelemetryExport {

    static final Duration SETTLE = Duration.ofMinutes(30);
    static final int BATCH = 500;

    private final TelemetrySettingsRepository settings;
    private final PhaseRunRepository phaseRuns;
    private final CardRepository cards;
    private final CardReviewReturnRepository returns;
    private final CardTimeEntryRepository entries;
    private final ModelPriceTable priceTable;
    private final TelemetryExporter exporter;
    private final Clock clock;
    private final Duration settle;

    /** {@code officium.telemetry.settle} (default 30 minutes) is only ever shortened by an integration test. */
    @Inject
    public TelemetryExport(TelemetrySettingsRepository settings, PhaseRunRepository phaseRuns, CardRepository cards,
            CardReviewReturnRepository returns, CardTimeEntryRepository entries, ModelPriceTable priceTable,
            TelemetryExporter exporter,
            @ConfigProperty(name = "officium.telemetry.settle", defaultValue = "PT30M") Duration settle) {
        this(settings, phaseRuns, cards, returns, entries, priceTable, exporter, Clock.systemUTC(), settle);
    }

    TelemetryExport(TelemetrySettingsRepository settings, PhaseRunRepository phaseRuns, CardRepository cards,
            CardReviewReturnRepository returns, CardTimeEntryRepository entries, ModelPriceTable priceTable,
            TelemetryExporter exporter, Clock clock) {
        this(settings, phaseRuns, cards, returns, entries, priceTable, exporter, clock, SETTLE);
    }

    private TelemetryExport(TelemetrySettingsRepository settings, PhaseRunRepository phaseRuns, CardRepository cards,
            CardReviewReturnRepository returns, CardTimeEntryRepository entries, ModelPriceTable priceTable,
            TelemetryExporter exporter, Clock clock, Duration settle) {
        this.settle = settle;
        this.settings = settings;
        this.phaseRuns = phaseRuns;
        this.cards = cards;
        this.returns = returns;
        this.entries = entries;
        this.priceTable = priceTable;
        this.exporter = exporter;
        this.clock = clock;
    }

    /** One tick over every project with export on; a project's failure never stops the others. */
    public void exportAll() {
        for (TelemetrySettings one : settings.listAll()) {
            exportOne(one);
        }
    }

    void exportOne(TelemetrySettings s) {
        Instant now = clock.instant();
        Instant upTo = now.minus(settle);
        List<PhaseRun> batch = phaseRuns.listByProjectBetween(s.projectId(), s.exportedUntil(), upTo, BATCH);
        if (batch.isEmpty()) {
            return;
        }
        List<TelemetrySpan> spans = spans(s.projectId(), batch);
        Instant advanced = batch.size() < BATCH ? upTo : batch.get(batch.size() - 1).at();
        if (spans.isEmpty()) {
            settings.save(s.attempted(now, 200, null, advanced));
            return;
        }
        TelemetryExporter.Result result = exporter.export(s.projectId(), s.endpoint(), s.headers(), spans);
        boolean ok = result.status() >= 200 && result.status() < 300;
        settings.save(s.attempted(now, result.status(), ok ? null : result.error(), ok ? advanced : null));
    }

    private List<TelemetrySpan> spans(UUID projectId, List<PhaseRun> batch) {
        Map<UUID, List<PhaseRun>> byCard = batch.stream()
                .collect(Collectors.groupingBy(PhaseRun::cardId, LinkedHashMap::new, Collectors.toList()));
        Map<UUID, List<PhaseRun>> allRuns = phaseRuns.listByCards(byCard.keySet()).stream()
                .collect(Collectors.groupingBy(PhaseRun::cardId));
        Map<UUID, List<com.javadaba.contexts.officium.domain.ReviewReturn>> sendBacks = returns
                .listByCards(byCard.keySet());
        var prices = priceTable.prices();
        List<TelemetrySpan> spans = new ArrayList<>();
        byCard.forEach((cardId, runs) -> cards.findById(projectId, cardId).ifPresent(card -> {
            Set<UUID> ids = runs.stream().map(PhaseRun::id).collect(Collectors.toSet());
            spans.addAll(CardTrace.spans(facts(card), allRuns.getOrDefault(cardId, runs),
                    sendBacks.getOrDefault(cardId, List.of()), entries.listByCard(cardId), ids, prices));
        }));
        return spans;
    }

    private static CardTrace.Facts facts(Card card) {
        return new CardTrace.Facts(card.id(), card.key(), card.category(), card.priority(), card.createdAt(),
                card.rejection());
    }
}
