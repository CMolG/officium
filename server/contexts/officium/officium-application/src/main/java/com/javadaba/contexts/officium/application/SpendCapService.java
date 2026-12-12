package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.CardRequest;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.ModelPrices;
import com.javadaba.contexts.officium.domain.SpendCapSettings;
import com.javadaba.contexts.officium.domain.SpendStop;
import com.javadaba.contexts.officium.domain.UsageCost;
import com.javadaba.contexts.officium.domain.ports.CardRequestRepository;
import com.javadaba.contexts.officium.domain.ports.CardTimeEntryRepository;
import com.javadaba.contexts.officium.domain.ports.SpendCapRepository;
import com.javadaba.contexts.officium.domain.ports.SpendStopRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The spend cap's decision (card://JAVA-2157, decisions 3 and 7). After a session report writes its rows, {@link
 * #evaluate} sums what each reported card has cost at API list prices and, at or past the card's cap, opens one stop;
 * the per-tool beat then answers with {@link #ordersFor}. Only an unattended report ({@code attended == false}) can
 * open a stop: a person's own session is never stopped, though its spend still counts. A project with no setting, or
 * a card with no cap in force, is never touched.
 */
@ApplicationScoped
public class SpendCapService {

    private final SpendCapRepository caps;
    private final SpendStopRepository stops;
    private final CardTimeEntryRepository entries;
    private final Supplier<ModelPrices> prices;
    private final Clock clock;
    private final CardRequestRepository requests;

    @Inject
    public SpendCapService(SpendCapRepository caps, SpendStopRepository stops, CardTimeEntryRepository entries,
            ModelPriceTable priceTable, CardRequestRepository requests) {
        this(caps, stops, entries, priceTable::prices, Clock.systemUTC(), requests);
    }

    SpendCapService(SpendCapRepository caps, SpendStopRepository stops, CardTimeEntryRepository entries,
            Supplier<ModelPrices> prices, Clock clock) {
        this(caps, stops, entries, prices, clock, null);
    }

    SpendCapService(SpendCapRepository caps, SpendStopRepository stops, CardTimeEntryRepository entries,
            Supplier<ModelPrices> prices, Clock clock, CardRequestRepository requests) {
        this.requests = requests;
        this.caps = caps;
        this.stops = stops;
        this.entries = entries;
        this.prices = prices;
        this.clock = clock;
    }

    /** A card a report touched, with what the cap decision needs of it. */
    public record Reported(UUID projectId, UUID cardId, Category category) {
    }

    /**
     * {@link #evaluate} that also asks the card's person: each stop closes the card's live agent request (its waiter's
     * session is ending) and opens the {@code spend-cap} one in the reporting agent's name. Nothing resumes the card
     * until the person answers.
     */
    public List<SpendStop> evaluate(List<Reported> cards, Boolean attended, String sessionRef, String machine,
            Actor agent) {
        List<SpendStop> opened = evaluate(cards, attended, sessionRef, machine);
        if (requests != null && agent != null) {
            opened.forEach(stop -> askPerson(stop, agent));
        }
        return opened;
    }

    private void askPerson(SpendStop stop, Actor agent) {
        Instant now = Instant.now(clock);
        requests.closeForCard(stop.cardId(), now);
        String unit = stop.unit() == SpendCapSettings.Unit.QUOTA_SHARE ? "% of the plan's quota" : " USD";
        String detail = "Spent " + stop.spent() + unit + " of a cap of " + stop.cap() + unit + ". Raise the cap "
                + "to resume the card, plan it again, or reject it.";
        requests.insert(CardRequest.openSpendCap(stop.projectId(), stop.cardId(), detail, agent, now));
    }

    /** The stops this report opened: empty for an attended or unsaid session, and for a card within its cap. */
    public List<SpendStop> evaluate(List<Reported> cards, Boolean attended, String sessionRef, String machine) {
        if (!Boolean.FALSE.equals(attended)) {
            return List.of();
        }
        Map<UUID, SpendCapSettings> settings = new HashMap<>();
        List<SpendStop> opened = new ArrayList<>();
        for (Reported card : cards) {
            SpendCapSettings setting = settings.computeIfAbsent(card.projectId(),
                    id -> caps.settings(id).map(SpendCapRepository.Stored::settings).orElse(SpendCapSettings.OFF));
            if (!setting.enabled()) {
                continue;
            }
            decide(card, setting, sessionRef, machine).filter(stops::insert).ifPresent(opened::add);
        }
        return opened;
    }

    private Optional<SpendStop> decide(Reported card, SpendCapSettings setting, String sessionRef,
            String machine) {
        Double override = caps.cardCap(card.cardId()).orElse(null);
        String category = card.category() == null ? "" : card.category().wire();
        var cap = setting.capFor(category, override);
        if (cap.isEmpty()) {
            return Optional.empty();
        }
        double spentUsd = UsageCost.of(entries.listByCard(card.cardId()), prices.get()).usd();
        if (setting.decide(category, override, spentUsd) != SpendCapSettings.Verdict.STOP) {
            return Optional.empty();
        }
        return Optional.of(SpendStop.open(card.projectId(), card.cardId(), setting.inUnit(spentUsd),
                cap.getAsDouble(), setting.unit(), sessionRef, machine, Instant.now(clock)));
    }

    /** Whether any of these projects has its caps on: the beat then asks the hook to report usage mid-run. */
    public boolean anyCapIn(List<UUID> projectIds) {
        return projectIds.stream().anyMatch(id -> caps.settings(id).map(s -> s.settings().enabled()).orElse(false));
    }

    /** The open stops among these cards: what the beat's answer orders the session to stop for. */
    public List<SpendStop> ordersFor(List<UUID> cardIds) {
        return cardIds.isEmpty() ? List.of() : stops.open(cardIds);
    }
}
