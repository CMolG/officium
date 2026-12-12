package com.javadaba.contexts.officium.domain.writing;

import com.javadaba.contexts.officium.domain.DocLint.Finding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The writing checker (JAVA-1830): the mechanical and heuristic rules of list v1 plus W7, one name per concept from
 * the project's term store. It only reports; nothing it finds refuses a write.
 */
public final class WritingCheck {

    /** A term as the checker needs it: the name to use and the words it replaces. */
    public record TermNames(String canonical, List<String> synonyms) {
    }

    private WritingCheck() {
    }

    public static List<Finding> check(String text, List<TermNames> terms) {
        List<Finding> out = new ArrayList<>();
        for (WritingText.Sentence sentence : WritingText.sentences(text)) {
            out.addAll(WritingRules.check(sentence));
            out.addAll(VoiceRules.check(sentence));
            out.addAll(synonyms(sentence, terms));
        }
        return out;
    }

    private static List<Finding> synonyms(WritingText.Sentence s, List<TermNames> terms) {
        List<Finding> out = new ArrayList<>();
        for (TermNames term : terms == null ? List.<TermNames>of() : terms) {
            for (String synonym : term.synonyms()) {
                Pattern whole = Pattern.compile("(?<![\\w-])" + Pattern.quote(synonym.toLowerCase(Locale.ROOT))
                        + "(?![\\w-])", Pattern.CASE_INSENSITIVE);
                if (whole.matcher(s.text()).find()) {
                    out.add(new Finding("writing.W7", s.line(), "\"" + synonym + "\" is not the project's name for "
                            + "this. Write \"" + term.canonical() + "\"."));
                }
            }
        }
        return out;
    }
}
