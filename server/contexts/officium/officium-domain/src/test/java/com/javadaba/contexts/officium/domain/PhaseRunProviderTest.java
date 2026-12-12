package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PhaseRunProviderTest {

    @Test
    void aRunWrittenBeforeProvidersReadsAsClaudeCode() {
        PhaseRun run = new PhaseRun(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Instant.EPOCH,
                ActorKind.AGENT, Status.DOING, Status.REVIEW, null, null, null, "claude-opus-5-5", "high");
        assertEquals("claude-code", run.provider());
    }

    @Test
    void aRunKeepsTheProviderItWasRecordedUnder() {
        PhaseRun run = new PhaseRun(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Instant.EPOCH,
                ActorKind.AGENT, Status.DOING, Status.REVIEW, null, null, null, "gpt-5-codex", "low", "codex");
        assertEquals("codex", run.provider());
    }
}
