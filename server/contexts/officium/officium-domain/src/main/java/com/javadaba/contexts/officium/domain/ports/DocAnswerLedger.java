package com.javadaba.contexts.officium.domain.ports;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Every ask and how it ended, to count answers against a project's monthly cap, to measure the feature and to
 * record a vote (JAVA-812). The question is stored only as a hash, never as text.
 */
public interface DocAnswerLedger {

    String ANSWERED = "answered";
    String NO_SOURCE = "no_source";
    String NO_ANSWER = "no_answer";
    String FAILED = "failed";
    String REFUSED = "refused";

    /** One ask: {@code id} is the answer's id when there was one; {@code cited} are the page paths it rests on. */
    record Entry(UUID id, UUID projectId, UUID accountId, String outcome, String questionHash, List<String> cited,
            String model, int sources, long latencyMs, int tokensIn, int tokensOut, double costUsd, Instant at) {
    }

    /** Answers given on the project since the instant: the cap counts these and nothing else. */
    int answeredSince(UUID projectId, Instant since);

    void record(Entry entry);

    /** True when the answer belongs to this account and project; {@code helpful} is stored, replacing an earlier vote. */
    boolean vote(UUID projectId, UUID accountId, UUID answerId, boolean helpful);
}
