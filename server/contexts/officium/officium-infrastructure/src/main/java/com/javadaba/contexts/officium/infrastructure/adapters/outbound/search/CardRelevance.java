package com.javadaba.contexts.officium.infrastructure.adapters.outbound.search;

import com.javadaba.contexts.officium.domain.Card;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * How well a card answers a text search (card://JAVA-2624), for {@code Sort.RELEVANCE}. The index already keeps only
 * cards holding every query term; this orders them. Each term counts once per field, weighted by where it is: the
 * title says what a card is, its tags what it is about, its description the detail, and its plan mostly what it
 * checked. A plan line such as "Decisions checked: ADR 0021" sits in nearly every refined card, so it weighs least.
 * The exact key and the whole query as a phrase in the title outrank everything else.
 */
record CardRelevance(boolean exactKey, boolean titlePhrase, int fieldScore) implements Comparable<CardRelevance> {

    static final int TITLE = 10;
    static final int TAG = 6;
    static final int DESCRIPTION = 3;
    static final int PLAN = 1;

    private static final Comparator<CardRelevance> ORDER = Comparator.comparing(CardRelevance::exactKey)
            .thenComparing(CardRelevance::titlePhrase).thenComparingInt(CardRelevance::fieldScore);

    /** Compare priority tiers before field totals, so no query length can outweigh a title phrase. */
    @Override
    public int compareTo(CardRelevance other) {
        return ORDER.compare(this, other);
    }

    static CardRelevance score(Card card, String text) {
        List<String> terms = CardTokenizer.queryTerms(text);
        if (terms.isEmpty()) {
            return new CardRelevance(false, false, 0);
        }
        Set<String> title = CardTokenizer.tokenize(card.title());
        Set<String> tags = CardTokenizer.tokenize(String.join(" ", card.tags()));
        Set<String> description = CardTokenizer.tokenize(card.description());
        Set<String> plan = CardTokenizer.tokenize(card.actionPlan());
        int score = 0;
        for (String term : terms) {
            score += (title.contains(term) ? TITLE : 0) + (tags.contains(term) ? TAG : 0)
                    + (description.contains(term) ? DESCRIPTION : 0) + (plan.contains(term) ? PLAN : 0);
        }
        List<String> phrase = CardTokenizer.phraseTerms(text);
        return new CardRelevance(card.key().equalsIgnoreCase(text.strip()),
                phrase.size() > 1 && phraseIn(phrase, card.title()), score);
    }

    /** Whether the query's words appear in the title in order and side by side, whole words only. */
    private static boolean phraseIn(List<String> terms, String title) {
        return Collections.indexOfSubList(CardTokenizer.phraseTerms(title), terms) >= 0;
    }
}
