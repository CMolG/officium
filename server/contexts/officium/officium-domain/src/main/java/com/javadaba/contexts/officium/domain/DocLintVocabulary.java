package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * The lint rule that needs a project's declared tag vocabulary (JAVA-2244): {@code frontmatter.tag-vocabulary}
 * for a tag outside it. Silent when the project declares none. Kept beside {@link DocLint}, which only reads the
 * text, and reading the tags with the same frontmatter pass.
 */
public final class DocLintVocabulary {

    private DocLintVocabulary() {
    }

    /** {@link DocLint#lint} plus the vocabulary findings: the one call a project-aware lint makes. */
    public static List<DocLint.Finding> lint(String body, DocFrontmatterPolicy policy) {
        List<DocLint.Finding> findings = new ArrayList<>(DocLint.lint(body));
        findings.addAll(check(body, policy.tagVocabulary()));
        return findings;
    }

    public static List<DocLint.Finding> check(String body, List<String> vocabulary) {
        if (vocabulary.isEmpty()) {
            return List.of();
        }
        DocLint.Run run = new DocLint.Run(body == null ? "" : body);
        run.frontmatter();
        if (!(run.fields.get("tags") instanceof List<?> tags)) {
            return List.of();
        }
        int line = run.fieldLines.getOrDefault("tags", 0);
        return tags.stream().map(String::valueOf).filter(tag -> !tag.isBlank() && !vocabulary.contains(tag))
                .map(tag -> new DocLint.Finding("frontmatter.tag-vocabulary", line,
                        "`" + tag + "` is not in the project's tag vocabulary: use one of " + preview(vocabulary)))
                .toList();
    }

    private static String preview(List<String> vocabulary) {
        String head = String.join(", ", vocabulary.stream().limit(12).toList());
        return vocabulary.size() > 12 ? head + " (and " + (vocabulary.size() - 12) + " more, see docs.schema)" : head;
    }
}
