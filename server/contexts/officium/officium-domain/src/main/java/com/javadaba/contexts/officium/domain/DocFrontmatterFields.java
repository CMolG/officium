package com.javadaba.contexts.officium.domain;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The frontmatter fields a search can filter on and show (JAVA-2245), read with {@link DocFrontmatter} and kept
 * only when {@link DocLint} would accept them: a page with a wrong {@code type} has no type here.
 */
public record DocFrontmatterFields(String type, String status, List<String> tags, List<String> audience,
        String description) {

    public static final Set<String> TYPES = DocLint.TYPES;
    public static final Set<String> STATUSES = DocLint.STATUSES;
    public static final Set<String> AUDIENCES = DocLint.AUDIENCES;

    /** The valid fields of the page's frontmatter, or null when it has none of them. */
    public static DocFrontmatterFields of(String body) {
        Map<String, Object> raw = DocFrontmatter.of(body);
        DocFrontmatterFields fields = new DocFrontmatterFields(scalar(raw, "type", TYPES),
                scalar(raw, "status", STATUSES), list(raw, "tags", null), list(raw, "audience", AUDIENCES),
                scalar(raw, "description", null));
        return fields.hasNoField() ? null : fields;
    }

    /** Not an {@code isX} getter, so the JSON a search returns carries no {@code empty} key. */
    public boolean hasNoField() {
        return type == null && status == null && tags.isEmpty() && audience.isEmpty() && description == null;
    }

    /** True when the page satisfies every filter that is set: a status, a type, and all the tags and audiences. */
    public static boolean matches(DocFrontmatterFields fields, String type, String status, List<String> tags,
            List<String> audience) {
        if (type == null && status == null && tags.isEmpty() && audience.isEmpty()) {
            return true;
        }
        return fields != null && (type == null || type.equals(fields.type()))
                && (status == null || status.equals(fields.status())) && fields.tags().containsAll(tags)
                && fields.audience().containsAll(audience);
    }

    private static String scalar(Map<String, Object> raw, String key, Set<String> allowed) {
        return raw.get(key) instanceof String text && !text.isBlank() && (allowed == null || allowed.contains(text))
                ? text
                : null;
    }

    @SuppressWarnings("unchecked")
    private static List<String> list(Map<String, Object> raw, String key, Set<String> allowed) {
        if (!(raw.get(key) instanceof List<?> items)) {
            return List.of();
        }
        return ((List<String>) items).stream().filter(item -> !item.isBlank())
                .filter(item -> allowed == null || allowed.contains(item)).distinct().toList();
    }
}
