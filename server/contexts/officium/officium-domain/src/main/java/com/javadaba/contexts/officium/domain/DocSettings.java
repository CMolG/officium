package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A project's documentation settings (JAVA-794). No stored row means the defaults, at version 0.
 * {@code iconCulture} picks the colour profile of the automatic icons (JAVA-1767); {@code policy} is the
 * frontmatter policy, off by default (JAVA-2244).
 */
public record DocSettings(UUID projectId, int historyDays, int version, Actor updatedBy, Instant updatedAt,
        String iconCulture, DocFrontmatterPolicy policy) {

    public static final int DEFAULT_HISTORY_DAYS = 15;
    public static final int MAX_HISTORY_DAYS = 3650;
    public static final String DEFAULT_ICON_CULTURE = "western";

    public DocSettings(UUID projectId, int historyDays, int version, Actor updatedBy, Instant updatedAt) {
        this(projectId, historyDays, version, updatedBy, updatedAt, DEFAULT_ICON_CULTURE);
    }

    public DocSettings(UUID projectId, int historyDays, int version, Actor updatedBy, Instant updatedAt,
            String iconCulture) {
        this(projectId, historyDays, version, updatedBy, updatedAt, iconCulture, DocFrontmatterPolicy.defaults());
    }

    public static DocSettings defaults(UUID projectId) {
        return new DocSettings(projectId, DEFAULT_HISTORY_DAYS, 0, null, null);
    }

    public DocSettings withHistoryDays(int days, Actor actor, Instant now) {
        if (days < 0 || days > MAX_HISTORY_DAYS) {
            throw OfficiumException.badRequest("invalid_history_days",
                    "History is kept for 0 to " + MAX_HISTORY_DAYS + " days");
        }
        return new DocSettings(projectId, days, version + 1, actor, now, iconCulture, policy);
    }

    public DocSettings withIconCulture(String culture, Actor actor, Instant now) {
        return new DocSettings(projectId, historyDays, version + 1, actor, now, culture, policy);
    }

    public DocSettings withPolicy(DocFrontmatterPolicy next, Actor actor, Instant now) {
        return new DocSettings(projectId, historyDays, version + 1, actor, now, iconCulture, next);
    }
}
