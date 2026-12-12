package com.javadaba.contexts.officium.domain;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The icon and colour a documentation page gets from its subject (JAVA-1767, {@code doc://contracts/doc-iconography}):
 * a deterministic reading of the rules' data, never a guess from the title or the body. Precedence: the longest
 * collection prefix, then the page {@code type}, then a {@code deprecated} status, then the first matching tag.
 *
 * <p>Built from the parsed data file, and refuses an invalid one so the API fails at boot: the same checks the
 * contract lists as the loader test.
 */
public record DocIconRules(String defaultCulture, Map<String, String> roles, Map<String, Map<String, String>> cultures,
        Map<String, Rule> collections, Map<String, String> types, Map<String, String> statuses,
        Map<String, String> tags) {

    private static final Pattern LUCIDE_ID = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    /** A collection's icon and the role whose colour it takes. */
    public record Rule(String icon, String role) {
    }

    /** What the rules chose: {@code role} is {@code null} for a type rule, which carries an icon and no colour. */
    public record Resolved(String icon, String role) {
    }

    public DocIconRules {
        Set<String> palette = new HashSet<>();
        Arrays.stream(ProjectColor.values()).forEach(c -> palette.add(c.wire()));
        roles.values().forEach(DocIconRules::requireLucide);
        if (new HashSet<>(roles.values()).size() != roles.size()) {
            throw invalid("each role needs its own icon");
        }
        if (!cultures.containsKey(defaultCulture)) {
            throw invalid("the default culture " + defaultCulture + " is not defined");
        }
        cultures.forEach((culture, colors) -> {
            if (!colors.keySet().equals(roles.keySet())) {
                throw invalid("culture " + culture + " must map every role and only them");
            }
            if (!palette.containsAll(colors.values()) || new HashSet<>(colors.values()).size() != colors.size()) {
                throw invalid("culture " + culture + " must use distinct colors of the palette");
            }
        });
        collections.values().forEach(rule -> {
            requireLucide(rule.icon());
            requireRole(roles, rule.role());
        });
        types.values().forEach(DocIconRules::requireLucide);
        statuses.values().forEach(role -> requireRole(roles, role));
        tags.values().forEach(role -> requireRole(roles, role));
    }

    /** The icon and role for a page or collection at {@code path}, empty when no rule answers (the default stays). */
    public Optional<Resolved> resolve(String path, Map<String, Object> frontmatter) {
        Optional<Rule> collection = collections.entrySet().stream()
                .filter(e -> path.equals(e.getKey()) || path.startsWith(e.getKey() + "/"))
                .max(java.util.Comparator.comparingInt(e -> e.getKey().length()))
                .map(Map.Entry::getValue);
        if (collection.isPresent()) {
            return collection.map(rule -> new Resolved(rule.icon(), rule.role()));
        }
        String type = frontmatter.get("type") instanceof String s ? s : null;
        if (type != null && types.containsKey(type)) {
            return Optional.of(new Resolved(types.get(type), null));
        }
        String status = frontmatter.get("status") instanceof String s ? s : null;
        if (status != null && statuses.containsKey(status)) {
            return Optional.of(forRole(statuses.get(status)));
        }
        List<?> pageTags = frontmatter.get("tags") instanceof List<?> l ? l : List.of();
        return tags.entrySet().stream().filter(e -> pageTags.contains(e.getKey())).findFirst()
                .map(e -> forRole(e.getValue()));
    }

    /** The colour a role takes in a culture; an unknown culture falls back to the default, never to an error. */
    public String color(String role, String culture) {
        return cultures.getOrDefault(culture, cultures.get(defaultCulture)).get(role);
    }

    public String normalizedCulture(String culture) {
        return cultures.containsKey(culture) ? culture : defaultCulture;
    }

    private Resolved forRole(String role) {
        return new Resolved(roles.get(role), role);
    }

    private static void requireRole(Map<String, String> roles, String role) {
        if (!roles.containsKey(role)) {
            throw invalid("unknown role " + role);
        }
    }

    private static void requireLucide(String icon) {
        if (SingleEmoji.is(icon) || !LUCIDE_ID.matcher(icon).matches() || icon.length() > DocNode.MAX_ICON_LENGTH) {
            throw invalid("\"" + icon + "\" is not a kebab-case Lucide id (an emoji is never automatic)");
        }
    }

    private static IllegalStateException invalid(String message) {
        return new IllegalStateException("Invalid doc-iconography.json: " + message);
    }
}
