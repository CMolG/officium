package com.javadaba.contexts.officium.domain;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A page's maturity is its frontmatter {@code status}; a status line written in the body is a second state
 * that nobody maintains (JAVA-2246). It fires on a bold or plain {@code Status:}-style label (a short fixed
 * list of languages) followed by a state word or emoji, before the first H2 or inside a quote. A value in
 * inline code is never seen, because the caller takes inline code out first.
 */
final class DocLintStatusLine {

    private static final Pattern QUOTE = Pattern.compile("^\\s*(?:>\\s*)+");
    private static final Pattern LIST_MARKER = Pattern.compile("^\\s*(?:[-*+]|\\d+[.)])\\s+");
    private static final Pattern LABELED = Pattern.compile(
            "^\\s*(?:\\*\\*|__)?(?:status|state|estado|statut|état|stato)(?:\\s*:\\s*(?:\\*\\*|__)?|(?:\\*\\*|__)\\s*:)\\s*(.*)$", // lang:es
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern CAPS_WORD = Pattern.compile("^\\p{Lu}{2,}\\b.*");
    private static final Pattern FIRST_WORD = Pattern.compile("^(\\p{L}+)");
    private static final Set<String> STATE_WORDS = Set.of("draft", "beta", "stable", "deprecated", "done",
            "proposed", "accepted", "complete", "completed", "partial", "pending", "wip", "blocked", "superseded",
            "obsolete", "archived",
            "borrador", "parcial", "completado", "completada", "pendiente", "bloqueado", "bloqueada", "obsoleto", // lang:es
            "obsoleta");

    private DocLintStatusLine() {
    }

    /** Reports a status line in {@code text} (a body line, inline code already out) when the scope allows it. */
    static void check(String text, int line, boolean seenH2, DocLintImages.Report report) {
        Matcher quote = QUOTE.matcher(text);
        boolean quoted = quote.find();
        if (seenH2 && !quoted) {
            return;
        }
        String rest = LIST_MARKER.matcher(quote.replaceFirst("")).replaceFirst("");
        Matcher labeled = LABELED.matcher(rest);
        if (labeled.matches() && statesAState(labeled.group(1))) {
            report.add("status.inline", line, "A status written in the body: a page's state belongs in its frontmatter "
                    + "`status`, using its page type's vocabulary. Ordinary pages also use a status notice. "
                    + "Work progress belongs on the page's card. Delete this line.");
        }
    }

    private static boolean statesAState(String value) {
        if (value.isEmpty()) {
            return false;
        }
        if (Character.getType(value.codePointAt(0)) == Character.OTHER_SYMBOL || CAPS_WORD.matcher(value).matches()) {
            return true;
        }
        Matcher word = FIRST_WORD.matcher(value);
        return word.find() && STATE_WORDS.contains(word.group(1).toLowerCase(Locale.ROOT));
    }
}
