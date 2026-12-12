package com.javadaba.contexts.officium.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A project's docs policy (JAVA-2244): whether an agent write that breaks the frontmatter is refused, and the tag
 * vocabulary pages may draw from. The defaults change nothing: warn, and no vocabulary.
 */
public record DocFrontmatterPolicy(Mode mode, List<String> tagVocabulary) {

    public enum Mode {
        WARN, REFUSE
    }

    public static final int MAX_TAGS = 200;
    public static final int MAX_TAG_LENGTH = 40;
    private static final Pattern KEBAB = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");

    public DocFrontmatterPolicy {
        tagVocabulary = List.copyOf(tagVocabulary);
    }

    public static DocFrontmatterPolicy defaults() {
        return new DocFrontmatterPolicy(Mode.WARN, List.of());
    }

    public static DocFrontmatterPolicy of(String mode, List<String> vocabulary) {
        return new DocFrontmatterPolicy(parseMode(mode), checked(vocabulary));
    }

    public boolean refuses() {
        return mode == Mode.REFUSE;
    }

    public String modeName() {
        return mode.name().toLowerCase(Locale.ROOT);
    }

    private static Mode parseMode(String mode) {
        if ("warn".equals(mode)) {
            return Mode.WARN;
        }
        if ("refuse".equals(mode)) {
            return Mode.REFUSE;
        }
        throw OfficiumException.badRequest("invalid_agent_frontmatter", "agentFrontmatter is warn or refuse");
    }

    private static List<String> checked(List<String> vocabulary) {
        if (vocabulary.size() > MAX_TAGS) {
            throw invalid("at most " + MAX_TAGS + " tags, got " + vocabulary.size());
        }
        var seen = new HashSet<String>();
        for (String tag : vocabulary) {
            if (tag == null || tag.length() < 1 || tag.length() > MAX_TAG_LENGTH) {
                throw invalid("a tag has 1 to " + MAX_TAG_LENGTH + " characters: `" + tag + "`");
            }
            if (!KEBAB.matcher(tag).matches()) {
                throw invalid("`" + tag + "` is not lowercase kebab-case");
            }
            if (!seen.add(tag)) {
                throw invalid("`" + tag + "` is listed twice");
            }
        }
        return vocabulary;
    }

    private static OfficiumException invalid(String why) {
        return OfficiumException.badRequest("invalid_tag_vocabulary", why);
    }
}
