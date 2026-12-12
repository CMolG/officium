package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardSearchCriteria;
import com.javadaba.contexts.officium.domain.Page;
import com.javadaba.contexts.officium.domain.Role;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Keeps search from being a yes/no oracle on a restricted security card's text (card://JAVA-871). A caller who may not
 * read such a card still finds it by its structure, but no text clause matches what was typed in it: the
 * redacted view hides the text, and a hit on the text would tell it back one probe at a time.
 */
final class RestrictedCardText {

    private static final int MAX_CANDIDATES = 20_000;

    private RestrictedCardText() {
    }

    /** {@code run} over every candidate, then the hits a text clause reached only through hidden text dropped, then paged. */
    static Page<Card> search(CardViewAssembler views, Role role, CardSearchCriteria criteria,
            Function<CardSearchCriteria, Page<Card>> run) {
        if (criteria.text() == null || criteria.text().isBlank() || role.atLeast(Role.EDITOR)) {
            return run.apply(criteria);
        }
        List<Card> hits = run.apply(criteria.withWindow(null, MAX_CANDIDATES)).items();
        Set<UUID> hidden = views.hiddenFrom(role, hits);
        List<Card> kept = hits.stream().filter(card -> !hidden.contains(card.id())).toList();
        return OffsetPaging.window(kept, criteria.cursor(), criteria.limit());
    }

    /** True when the text of the candidates must not narrow them: this role cannot read every card in the project. */
    static boolean textBlind(Role role) {
        return !role.atLeast(Role.EDITOR);
    }

    /** The candidates matched and sorted as their text-blanked copies, returned as the cards themselves. */
    static List<Card> matchAndSort(CardViewAssembler views, Role role, List<Card> candidates, Predicate<Card> matches,
            Function<List<Card>, List<Card>> sorter) {
        Set<UUID> hidden = views.hiddenFrom(role, candidates);
        Map<UUID, Card> originals = candidates.stream().collect(Collectors.toMap(Card::id, card -> card, (a, b) -> a));
        List<Card> matched = candidates.stream()
                .filter(card -> !card.deleted())
                .map(card -> hidden.contains(card.id()) ? card.withoutText() : card)
                .filter(matches)
                .toList();
        return sorter.apply(matched).stream().map(card -> originals.get(card.id())).toList();
    }
}
