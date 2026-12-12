package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JAVA-2227: a run config names the provider it runs on; an absent provider is Claude Code. */
class ProviderRunConfigTest {

    private static final ProviderCatalog CATALOG = ProviderCatalog.seeded();

    private static Map<String, Map<String, Object>> cellRows(Map<String, Object> cell) {
        return Map.of("bug", Map.of("action", cell));
    }

    @Test
    void aCellStoredBeforeProvidersReadsAsClaudeCodeAndKeepsItsModelAndEffort() {
        RunMatrix runs = RunMatrix.fromWire(cellRows(Map.of("model", "claude-opus-5-5", "effort", "high")));

        RunConfig read = runs.resolve("bug", Phase.ACTION, null).orElseThrow();

        assertThat(read.provider()).isEqualTo("claude-code");
        assertThat(read.toWire()).containsEntry("provider", "claude-code")
                .containsEntry("model", "claude-opus-5-5").containsEntry("effort", "high");
    }

    @Test
    void theWireRoundTripKeepsTheProvider() {
        Map<String, Object> cell = Map.of("provider", "codex", "model", "gpt-5-codex", "effort", "medium");

        RunMatrix runs = RunMatrix.fromWire(cellRows(cell));

        assertThat(runs.toWire().get("bug")).isEqualTo(Map.of("action", runs.cells().get("bug").get(Phase.ACTION)
                .toWire()));
        assertThat(runs.resolve("bug", Phase.ACTION, null).orElseThrow().provider()).isEqualTo("codex");
    }

    @Test
    void aProviderOutsideTheClosedListIsRefusedNamingTheKnownOnes() {
        RunMatrix runs = RunMatrix
                .fromWire(cellRows(Map.of("provider", "gemini", "model", "gemini-3", "effort", "low")));

        assertThatThrownBy(() -> runs.validate(CATALOG)).isInstanceOf(OfficiumException.class)
                .hasMessageContaining("claude-code").hasMessageContaining("codex").hasMessageContaining("local");
    }

    @Test
    void effortFollowsTheProvider() {
        assertThatThrownBy(() -> validate("codex", "gpt-5-codex", "max")).hasMessageContaining("low, medium, high");
        assertThatThrownBy(() -> validate("local", "qwen3-coder", "high")).isInstanceOf(OfficiumException.class);
        assertThatThrownBy(() -> validate("claude-code", "claude-opus-5-5", null))
                .hasMessageContaining("needs its effort");
        validate("codex", "gpt-5-codex", "high");
        validate("claude-code", "claude-opus-5-5", "max");
    }

    @Test
    void aProviderWithNoEffortsTakesNullAndReadsBackNull() {
        RunMatrix runs = validate("local", "qwen3-coder", null);

        RunConfig read = runs.resolve("bug", Phase.ACTION, null).orElseThrow();

        assertThat(read.effort()).isNull();
        assertThat(read.toWire()).containsEntry("provider", "local").containsEntry("effort", null);
    }

    @Test
    void aFourthProviderRowIsAcceptedWithNoCodeChange() {
        ProviderCatalog extended = () -> List.of(new Provider("claude-code", "Claude Code",
                List.of("low", "medium", "high", "xhigh", "max")), new Provider("acme", "Acme", List.of("high")));

        RunMatrix.fromWire(cellRows(Map.of("provider", "acme", "model", "acme-1", "effort", "high")))
                .validate(extended);

        assertThatThrownBy(() -> RunMatrix.fromWire(cellRows(Map.of("provider", "acme", "model", "acme-1",
                "effort", "low"))).validate(extended)).hasMessageContaining("high");
    }

    @Test
    void aRoleOverrideKeepsItsOwnProvider() {
        Map<String, Object> cell = Map.of("provider", "claude-code", "model", "claude-sonnet-5-5", "effort", "medium",
                "roles", Map.of("core-implementer", Map.of("provider", "codex", "model", "gpt-5-codex",
                        "effort", "low")));
        RunMatrix runs = RunMatrix.fromWire(cellRows(cell));
        runs.validate(CATALOG);

        assertThat(runs.resolve("bug", Phase.ACTION, "core-implementer").orElseThrow().provider())
                .isEqualTo("codex");
        assertThat(runs.resolve("bug", Phase.ACTION, "code-reviewer").orElseThrow().provider())
                .isEqualTo("claude-code");
    }

    private static RunMatrix validate(String provider, String model, String effort) {
        Map<String, Object> cell = new java.util.LinkedHashMap<>();
        cell.put("provider", provider);
        cell.put("model", model);
        cell.put("effort", effort);
        RunMatrix runs = RunMatrix.fromWire(cellRows(cell));
        runs.validate(CATALOG);
        return runs;
    }
}
