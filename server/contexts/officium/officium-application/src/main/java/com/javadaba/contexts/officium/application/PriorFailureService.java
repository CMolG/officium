package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.application.backlog.RestrictedCardFilter;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardKeys;
import com.javadaba.contexts.officium.domain.CardVisibility;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.PriorFailureSettings;
import com.javadaba.contexts.officium.domain.PriorFailures;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.EscapedDefectRepository;
import com.javadaba.contexts.officium.domain.ports.PriorFailureRepository;
import com.javadaba.contexts.officium.domain.ports.QualitySettingsRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * What the cards around a planned card failed on (card://JAVA-1803): the send-backs and escaped defects of the window,
 * read for one card under the project's settings. Read-only; the caller says which paths its plan touches and which
 * cards touched them, because Officium holds no repository.
 */
@ApplicationScoped
public class PriorFailureService {

    /** The most rows of each kind one answer reads: a fixed cost however long the project's history grows. */
    static final int ROWS_CAP = 2000;

    static final int MAX_PATHS = 20;
    static final int MAX_PATH_CHARS = 300;
    static final int MAX_KEYS_PER_PATH = 30;

    private static final Pattern RECALL_KEY = Pattern.compile("[a-zA-Z][a-zA-Z0-9]{1,9}-[1-9][0-9]{0,8}");
    private static final Pattern KEY = Pattern.compile("^[A-Za-z][A-Za-z0-9]*-\\d+$");

    /** A path the plan names, with the keys of the cards whose commits touched it. */
    public record Touched(String path, List<String> cards) {
    }

    /** The answer, with the settings it was read under and the window it covers. */
    public record Answer(String card, PriorFailureSettings settings, boolean customSettings, Instant from, Instant to,
            PriorFailures failures, boolean windowTruncated, PriorKnowledge.Result evidence) {
    }

    private final CardRepository cards;
    private final ProjectAccessGuard guard;
    private final PriorFailureRepository rows;
    private final QualitySettingsRepository settings;
    private final RestrictedCardFilter readable;
    private final Clock clock;
    private final PriorKnowledge knowledge;

    @Inject
    public PriorFailureService(CardRepository cards, ProjectAccessGuard guard, PriorFailureRepository rows,
            QualitySettingsRepository settings, RestrictedCardFilter readable, EscapedDefectRepository defects) {
        this(cards, guard, rows, settings, readable, defects, Clock.systemUTC());
    }

    PriorFailureService(CardRepository cards, ProjectAccessGuard guard, PriorFailureRepository rows,
            QualitySettingsRepository settings, RestrictedCardFilter readable, EscapedDefectRepository defects,
            Clock clock) {
        this.knowledge = new PriorKnowledge(cards, readable, defects);
        this.readable = readable;
        this.cards = cards;
        this.guard = guard;
        this.rows = rows;
        this.settings = settings;
        this.clock = clock;
    }

    /** The failure history around the card {@code keyOrId}; refused with {@code invalid_touched} when a limit is passed. */
    public Answer answer(UUID accountId, UUID projectId, String keyOrId, List<Touched> touched) {
        return answer(accountId, projectId, keyOrId, touched, null);
    }

    public Answer answer(UUID accountId, UUID projectId, String keyOrId, List<Touched> touched, List<String> recall) {
        Role role = guard.requireAtLeast(projectId, accountId, Role.VIEWER).role();
        Card planned = requireCard(projectId, role, keyOrId);
        Map<String, Set<String>> paths = paths(touched);
        Optional<PriorFailureSettings> stored = settings.priorFailures(projectId);
        PriorFailureSettings effective = stored.orElse(PriorFailureSettings.DEFAULTS);
        if (recall == null)
            recall = origins(paths, planned.key(), effective.maxCards());
        if (recall.size() > effective.maxCards()) {
            throw invalid("recall takes at most " + effective.maxCards() + " keys");
        }
        Set<String> requested = new LinkedHashSet<>();
        for (String key : recall) {
            if (key == null || !RECALL_KEY.matcher(key).matches()) {
                throw invalid("recall expects card keys");
            }
            requested.add(key.toUpperCase(Locale.ROOT));
        }
        Instant to = clock.instant();
        Instant from = to.minus(Duration.ofDays(effective.windowDays()));
        PriorFailureRepository.Window window = rows.window(projectId, from, ROWS_CAP);
        var failures = PriorFailures.answer(planned, window.rows(), paths, effective);
        var evidence = knowledge.read(projectId, role, failures, requested, effective.maxFindings());
        return new Answer(planned.key(), effective, stored.isPresent(), from, to,
                withoutHiddenText(failures, evidence.readableKeys()), window.truncated(), evidence);
    }

    /** A neighbour on a card the role cannot read keeps its key and reasons but loses its title and quote. */
    private static PriorFailures withoutHiddenText(PriorFailures answer, Set<String> visible) {
        List<PriorFailures.Item> items = answer.items().stream().map(item -> !visible.contains(item.failure().cardKey())
                ? new PriorFailures.Item(masked(item.failure()), item.bases(), item.paths())
                : item).toList();
        return new PriorFailures(items, answer.recurring(), answer.droppedCards(), answer.droppedFindings());
    }

    private static PriorFailures.Failure masked(PriorFailures.Failure f) {
        return new PriorFailures.Failure(f.id(), f.kind(), f.category(), f.cardKey(), f.signals(), f.at(),
                f.reasons(), f.ruleViolations(), "", CardVisibility.PLACEHOLDER_TITLE, f.from(), f.to(), f.role());
    }

    private Card requireCard(UUID projectId, Role role, String keyOrId) {
        Optional<Card> found = CardKeys.looksLikeKey(keyOrId)
                ? cards.findByKey(projectId, keyOrId)
                : findById(projectId, keyOrId);
        return found.filter(card -> !card.deleted())
                .filter(card -> readable.hiddenKeys(role, List.of(card)).isEmpty())
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No such card"));
    }

    private Optional<Card> findById(UUID projectId, String keyOrId) {
        try {
            return cards.findById(projectId, UUID.fromString(keyOrId));
        } catch (IllegalArgumentException ex) {
            return cards.findByKey(projectId, keyOrId);
        }
    }

    /** The touched paths checked against the limits, the duplicate paths and keys merged. */
    static Map<String, Set<String>> paths(List<Touched> touched) {
        if (touched.size() > MAX_PATHS) {
            throw invalid("touched takes at most " + MAX_PATHS + " paths");
        }
        Map<String, Set<String>> paths = new LinkedHashMap<>();
        for (Touched entry : touched) {
            if (entry == null || entry.cards() == null) {
                throw invalid("a touched entry needs a path and card keys");
            }
            String path = entry.path() == null ? "" : entry.path();
            if (path.isBlank() || path.length() > MAX_PATH_CHARS) {
                throw invalid("a touched path is 1 to " + MAX_PATH_CHARS + " characters");
            }
            if (entry.cards().size() > MAX_KEYS_PER_PATH) {
                throw invalid("a touched path names at most " + MAX_KEYS_PER_PATH + " cards");
            }
            Set<String> keys = paths.computeIfAbsent(path, p -> new LinkedHashSet<>());
            for (String key : entry.cards()) {
                if (key == null || !KEY.matcher(key).matches()) {
                    throw invalid("not a card key: " + key);
                }
                keys.add(key.toUpperCase(Locale.ROOT));
            }
        }
        return paths;
    }

    /** One vote per path. Ties keep the caller's order, typically newest commit first. */
    static List<String> origins(Map<String, Set<String>> paths, String current, int limit) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (var keys : paths.values()) {
            for (String key : keys) {
                if (!current.equalsIgnoreCase(key) && RECALL_KEY.matcher(key).matches())
                    counts.merge(key, 1, Integer::sum);
            }
        }
        return counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(limit).map(Map.Entry::getKey).toList();
    }

    private static OfficiumException invalid(String message) {
        return OfficiumException.badRequest("invalid_touched", message);
    }
}
