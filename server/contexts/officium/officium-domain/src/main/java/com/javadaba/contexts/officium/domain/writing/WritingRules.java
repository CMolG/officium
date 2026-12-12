package com.javadaba.contexts.officium.domain.writing;

import com.javadaba.contexts.officium.domain.DocLint.Finding;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The mechanical rules of list v1 (JAVA-1830): W1 length, W5 semicolons, W8 must and can, W9 asides. */
final class WritingRules {

    static final int MAX_WORDS = 25;
    static final int MAX_STEP_WORDS = 20;

    private static final Pattern SEMICOLON = Pattern.compile(";");
    private static final Pattern SHOULD_MAY = Pattern.compile("\\b(should|may)\\b(?!\\s+\\d)");
    private static final Pattern ASIDE = Pattern.compile("\\(([^()]*)\\)");

    private WritingRules() {
    }

    static List<Finding> check(WritingText.Sentence s) {
        List<Finding> out = new ArrayList<>();
        int limit = s.step() ? MAX_STEP_WORDS : MAX_WORDS;
        if (s.words() > limit) {
            out.add(new Finding("writing.W1", s.line(), "\"" + s.lead() + "\" has " + s.words()
                    + " words. Keep a " + (s.step() ? "step" : "sentence") + " to " + limit + " or fewer."));
        }
        if (SEMICOLON.matcher(s.text()).find()) {
            out.add(new Finding("writing.W5", s.line(), "\"" + s.lead()
                    + "\" has a semicolon. Split it into two sentences."));
        }
        Matcher requirement = SHOULD_MAY.matcher(s.text());
        if (requirement.find()) {
            out.add(requirementFinding(s, requirement.group(1)));
        }
        Matcher aside = ASIDE.matcher(s.text());
        while (aside.find()) {
            if (aside.group(1).strip().split("\\s+").length >= 2) {
                out.add(new Finding("writing.W9", s.line(), "\"" + s.lead()
                        + "\" has an aside in parentheses. Put it in its own sentence."));
                break;
            }
        }
        return out;
    }

    private static Finding requirementFinding(WritingText.Sentence s, String word) {
        String use = word.equals("should") ? "must" : "can";
        return new Finding("writing.W8", s.line(), "\"" + s.lead() + "\" uses \"" + word + "\". Write \"" + use
                + "\" for a requirement or a possibility.");
    }
}
