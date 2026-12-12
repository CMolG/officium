package com.javadaba.contexts.officium.domain;

import java.util.Map;

/** A page's frontmatter fields as {@link DocLint} reads them: strings, and lists for {@code tags}/{@code audience}. */
public final class DocFrontmatter {

    private DocFrontmatter() {
    }

    public static Map<String, Object> of(String body) {
        DocLint.Run run = new DocLint.Run(body == null ? "" : body);
        run.frontmatter();
        return Map.copyOf(run.fields);
    }
}
