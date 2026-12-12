package com.javadaba.contexts.officium.domain;

import java.util.List;

/**
 * One search result: the page without its body, the excerpt that shows why it matched (empty past the first
 * {@link DocSearchQuery#SNIPPETS}) and the page's valid frontmatter fields, null when it has none (JAVA-2245).
 */
public record DocSearchHit(DocPageSummary page, List<DocSnippet.Part> snippet, DocFrontmatterFields frontmatter) {
}
