package com.javadaba.contexts.officium.domain.writing;

import com.javadaba.contexts.officium.domain.DocLint.Finding;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The heuristic rules of list v1 (JAVA-1830): W4 active voice and W3 condition and purpose first. */
final class VoiceRules {

    private static final String IRREGULAR = "built|done|given|made|run|sent|set|shown|taken|written|kept|left|read|"
            + "found|known|seen|chosen|held|put|stored|lost|begun";
    /** A form of be or get, at most one -ly word, then a participle. No -en suffix pattern: it hits "green". */
    private static final Pattern PASSIVE = Pattern.compile(
            "\\b(is|are|was|were|be|been|being|get|gets|got)\\s+(?:\\w+ly\\s+)?(\\w+ed|" + IRREGULAR + ")\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CONDITION = Pattern.compile("\\b(if|when|unless|once|before|after)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PURPOSE = Pattern.compile("\\bto\\s+[a-z]+\\b");
    private static final Pattern LEADING_CONDITION = Pattern.compile(
            "^\\s*(if|when|unless|once|before|after|to)\\b", Pattern.CASE_INSENSITIVE);

    private VoiceRules() {
    }

    static List<Finding> check(WritingText.Sentence s) {
        List<Finding> out = new ArrayList<>();
        if (PASSIVE.matcher(s.text()).find()) {
            out.add(new Finding("writing.W4", s.line(), "\"" + s.lead()
                    + "\" looks passive. Name who or what acts."));
        }
        if (s.step() && !LEADING_CONDITION.matcher(s.text()).find() && hasLaterCondition(s.text())) {
            out.add(new Finding("writing.W3", s.line(), "\"" + s.lead()
                    + "\" puts the condition or the purpose after the action. Move it first."));
        }
        return out;
    }

    private static boolean hasLaterCondition(String text) {
        int comma = text.indexOf(',');
        String rest = comma < 0 ? text : text.substring(comma + 1);
        String afterFirstClause = comma < 0 ? text.substring(Math.min(text.length(), firstWordEnd(text))) : rest;
        return CONDITION.matcher(afterFirstClause).find() || PURPOSE.matcher(afterFirstClause).find();
    }

    private static int firstWordEnd(String text) {
        int space = text.indexOf(' ');
        return space < 0 ? text.length() : space;
    }
}
