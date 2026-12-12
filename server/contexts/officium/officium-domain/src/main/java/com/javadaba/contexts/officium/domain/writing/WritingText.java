package com.javadaba.contexts.officium.domain.writing;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits prose into sentences for the writing checker (JAVA-1830). What is out of scope (frontmatter, fenced and
 * inline code, quotes, URLs, headings and table rows) is masked: a masked span counts as one word, so a long quote
 * never makes a sentence long and never hides a rule inside it.
 */
public final class WritingText {

    /** One sentence: its text with spans masked, its 1-based line and whether it sits in an ordered-list step. */
    public record Sentence(String text, int line, boolean step) {

        public int words() {
            String trimmed = text.strip();
            return trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
        }

        /** The first eight words, for a message. */
        public String lead() {
            String[] words = text.strip().split("\\s+");
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < Math.min(8, words.length); i++) {
                out.append(i == 0 ? "" : " ").append(words[i]);
            }
            return out + (words.length > 8 ? "..." : "");
        }
    }

    static final String MASK = "\u0001";

    private static final Pattern STEP = Pattern.compile("^\\s*\\d+[.)]\\s+(.*)$");
    private static final Pattern BULLET = Pattern.compile("^\\s*[-*+]\\s+(.*)$");
    private static final Pattern INLINE_CODE = Pattern.compile("`[^`\\n]*`");
    private static final Pattern QUOTE = Pattern.compile("\"[^\"\\n]*\"|\u201c[^\u201d\\n]*\u201d");
    private static final Pattern URL = Pattern.compile("https?://\\S+|\\b[a-z]+://\\S+");
    private static final Pattern ABBREVIATION = Pattern.compile("\\b(e\\.g|i\\.e|etc|vs|cf)\\.",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DECIMAL = Pattern.compile("(\\d)\\.(\\d)");
    private static final Pattern CARD_KEY = Pattern.compile("\\b[A-Z]{2,10}-\\d+\\b");
    private static final Pattern BOUNDARY = Pattern.compile("(?<=[.!?])\\s+(?=[A-Z0-9\"\u201c(\\u0001])");

    private WritingText() {
    }

    /** The sentences of a text, in order. */
    public static List<Sentence> sentences(String text) {
        List<Sentence> out = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return out;
        }
        String[] lines = text.replace("\r\n", "\n").split("\n", -1);
        int start = frontmatterEnd(lines);
        boolean fenced = false;
        StringBuilder paragraph = new StringBuilder();
        int paragraphLine = 0;
        boolean paragraphStep = false;
        for (int i = start; i < lines.length; i++) {
            String line = lines[i];
            if (line.strip().startsWith("```") || line.strip().startsWith("~~~")) {
                fenced = !fenced;
                flush(out, paragraph, paragraphLine, paragraphStep);
                continue;
            }
            if (fenced) {
                continue;
            }
            String stripped = line.strip();
            if (stripped.isEmpty() || stripped.startsWith("#") || stripped.startsWith("|")
                    || stripped.startsWith(">")) {
                flush(out, paragraph, paragraphLine, paragraphStep);
                continue;
            }
            Matcher step = STEP.matcher(line);
            Matcher bullet = BULLET.matcher(line);
            if (step.matches() || bullet.matches()) {
                flush(out, paragraph, paragraphLine, paragraphStep);
                paragraphStep = step.matches();
                paragraphLine = i + 1;
                paragraph.append(step.matches() ? step.group(1) : bullet.group(1));
                continue;
            }
            if (paragraph.length() == 0) {
                paragraphLine = i + 1;
                paragraphStep = false;
            } else {
                paragraph.append(' ');
            }
            paragraph.append(stripped);
        }
        flush(out, paragraph, paragraphLine, paragraphStep);
        return out;
    }

    private static int frontmatterEnd(String[] lines) {
        if (lines.length == 0 || !lines[0].strip().equals("---")) {
            return 0;
        }
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].strip().equals("---")) {
                return i + 1;
            }
        }
        return 0;
    }

    private static void flush(List<Sentence> out, StringBuilder paragraph, int line, boolean step) {
        if (paragraph.length() == 0) {
            return;
        }
        String masked = mask(paragraph.toString());
        paragraph.setLength(0);
        for (String part : BOUNDARY.split(masked)) {
            if (!part.isBlank()) {
                out.add(new Sentence(part.strip().replace('\u0002', '.'), line, step));
            }
        }
    }

    /** Masks code, quotes and URLs, and hides the full stops that do not end a sentence. */
    static String mask(String text) {
        String s = INLINE_CODE.matcher(text).replaceAll(MASK);
        s = QUOTE.matcher(s).replaceAll(MASK);
        s = URL.matcher(s).replaceAll(MASK);
        s = CARD_KEY.matcher(s).replaceAll(MASK);
        s = ABBREVIATION.matcher(s).replaceAll(m -> m.group().replace('.', '\u0002'));
        return DECIMAL.matcher(s).replaceAll("$1\u0002$2");
    }
}
