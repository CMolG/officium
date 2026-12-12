package com.javadaba.contexts.officium.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.javadaba.contexts.officium.domain.ports.RoleCatalog.CapabilityContent;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CapabilityFilterTest {

    private static final RunConfig CLAUDE = new RunConfig("claude-code", "claude-sonnet-5-5", null);
    private static final RunConfig CODEX = new RunConfig("codex", "gpt-5", null);

    private static CapabilityContent cap(String key, Map<String, Object> extra) {
        Map<String, Object> spec = new java.util.HashMap<>(Map.of(
                "roles", List.of("designer"), "providers", List.of("anthropic-subscription"), "toolTier", "comment"));
        spec.putAll(extra);
        return new CapabilityContent(key, 1, spec);
    }

    private static List<String> allowed(RunConfig cell, ToolTier tier, Set<String> ready, CapabilityContent... caps) {
        return CapabilityFilter.allowed("designer", cell, tier, List.of(caps), ready);
    }

    @Test
    void aRoleGetsOnlyTheCapabilitiesThatNameIt() {
        CapabilityContent other = cap("b", Map.of("roles", List.of("tester")));
        assertEquals(List.of("a"), allowed(CLAUDE, ToolTier.WRITE, null, cap("a", Map.of()), other));
    }

    @Test
    void aClaudeCodeCellSatisfiesTheSubscriptionAndAnotherProviderGetsNone() {
        assertEquals(List.of("a"), allowed(CLAUDE, ToolTier.WRITE, null, cap("a", Map.of())));
        assertEquals(List.of(), allowed(CODEX, ToolTier.WRITE, null, cap("a", Map.of())));
    }

    @Test
    void aCapabilityMarkedUnavailableOnTheProviderIsDropped() {
        assertEquals(List.of(), allowed(CLAUDE, ToolTier.WRITE, null,
                cap("a", Map.of("unavailableOn", List.of("claude-code")))));
    }

    @Test
    void modelsEmptyMeansAnyAndAListMustHoldTheCellModel() {
        CapabilityContent open = cap("open", Map.of());
        CapabilityContent match = cap("match", Map.of("models", List.of("anthropic-subscription/claude-sonnet-5-5")));
        CapabilityContent miss = cap("miss", Map.of("models", List.of("anthropic-subscription/claude-opus-5-5")));
        assertEquals(List.of("match", "open"), allowed(CLAUDE, ToolTier.WRITE, null, open, match, miss));
    }

    @Test
    void aCommentTierCellNeverGetsAWriteCapability() {
        CapabilityContent write = cap("w", Map.of("toolTier", "write"));
        assertEquals(List.of("c"), allowed(CLAUDE, ToolTier.COMMENT, null, write, cap("c", Map.of())));
    }

    @Test
    void readinessNullFiltersNothingAndASetKeepsOnlyItsIds() {
        CapabilityContent a = cap("a", Map.of());
        CapabilityContent b = cap("b", Map.of());
        assertEquals(List.of("a", "b"), allowed(CLAUDE, ToolTier.WRITE, null, a, b));
        assertEquals(List.of("b"), allowed(CLAUDE, ToolTier.WRITE, Set.of("b"), a, b));
        assertEquals(List.of(), allowed(CLAUDE, ToolTier.WRITE, Set.of(), a, b));
    }
}
