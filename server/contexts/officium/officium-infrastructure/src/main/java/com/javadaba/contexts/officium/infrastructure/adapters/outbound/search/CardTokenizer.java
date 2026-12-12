package com.javadaba.contexts.officium.infrastructure.adapters.outbound.search;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whitespace/lowercase tokenizer for {@link RoaringBitmapSearchAdapter}'s inverted index
 * (2026-09-19 backend comparison, promoted to production 2026-09-20 --
 * {@code doc://history/plans/2026-09-19-officium-busqueda-backends-benchmark}). Deliberately simple:
 * no stemming or stop-words, same tokenization on index and query so exact-token AND matches what a
 * user typed.
 */
final class CardTokenizer {

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+(?:-[\\p{L}\\p{N}]+)*");

    private CardTokenizer() {
    }

    /** Text compounds retain their whole spelling and each component (card://JAVA-2624). */
    static Set<String> tokenize(String... texts) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String text : texts) {
            for (String term : queryTerms(text)) {
                tokens.add(term);
                for (String component : term.split("-")) {
                    tokens.add(fold(component));
                }
            }
        }
        return tokens;
    }

    /** The actual key contributes its full spelling and number, never its project prefix. */
    static Set<String> tokenizeKey(String key) {
        if (key == null || key.isBlank()) {
            return Set.of();
        }
        String normalized = key.toLowerCase(Locale.ROOT);
        return Set.of(normalized, normalized.substring(normalized.lastIndexOf('-') + 1));
    }

    /** AND whole query terms. A compound must not require a key's unindexed prefix. */
    static List<String> queryTerms(String text) {
        return List.copyOf(new LinkedHashSet<>(phraseTerms(text)));
    }

    /** Phrase positions retain repetitions, unlike bitmap membership and per-term scoring. */
    static List<String> phraseTerms(String text) {
        List<String> words = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Matcher matcher = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            words.add(word.contains("-") ? word : fold(word));
        }
        return List.copyOf(words);
    }

    /**
     * A simple English plural folded to its singular, the same on index and query (card://JAVA-2624: "ADR" never
     * found "ADRs"): {@code policies} to {@code policy}, {@code decisions} to {@code decision}. Words ending in
     * {@code ss}, {@code us} or {@code is} ({@code class}, {@code status}, {@code analysis}) and words of three
     * letters or fewer stay as they are. Folding both sides keeps it exact: a wrong fold of a rare word only
     * merges it with its own singular.
     */
    static String fold(String word) {
        if (word.length() <= 3 || !word.endsWith("s") || word.endsWith("ss") || word.endsWith("us")
                || word.endsWith("is")) {
            return word;
        }
        return word.length() > 4 && word.endsWith("ies")
                ? word.substring(0, word.length() - 3) + "y"
                : word.substring(0, word.length() - 1);
    }
}
