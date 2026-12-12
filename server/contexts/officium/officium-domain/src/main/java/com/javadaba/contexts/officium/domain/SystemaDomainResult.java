package com.javadaba.contexts.officium.domain;

import java.util.UUID;

/**
 * One domain's result on a snapshot. {@code score} is null when nothing was measured; the lists are JSON arrays.
 * {@code findingsJson} holds the structured findings with stable ids that a sweep compares (card://JAVA-1602).
 */
public record SystemaDomainResult(UUID snapshotId, String domain, Integer score, String subMetricsJson,
        String modifiersJson, String highlightsJson, String insightsJson, String findingsJson) {

    public SystemaDomainResult(UUID snapshotId, String domain, Integer score, String subMetricsJson,
            String modifiersJson, String highlightsJson, String insightsJson) {
        this(snapshotId, domain, score, subMetricsJson, modifiersJson, highlightsJson, insightsJson, "[]");
    }
}
