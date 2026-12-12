package com.javadaba.contexts.officium.domain;

import java.util.Set;

/**
 * The only attribute names an exported span may carry (card://JAVA-2160, decision 4). A span refuses any other at
 * construction, so no card text, plan, comment, path, name or machine can ride along by accident.
 */
public final class TelemetryAttributes {

    public static final String PROJECT_ID = "officium.project.id";
    public static final String SAMPLE = "officium.sample";
    public static final String CARD_KEY = "officium.card.key";
    public static final String CARD_CATEGORY = "officium.card.category";
    public static final String CARD_PRIORITY = "officium.card.priority";
    public static final String CARD_OUTCOME = "officium.card.outcome";
    public static final String REJECTION_REASON = "officium.rejection.reason";
    public static final String PHASE = "officium.phase";
    public static final String PHASE_NEXT = "officium.phase.next";
    public static final String ROLE = "officium.role";
    public static final String MODEL = "gen_ai.request.model";
    public static final String EFFORT = "officium.effort";
    public static final String WORK_PROFILE = "officium.work_profile";
    public static final String ACTOR_KIND = "officium.actor.kind";
    public static final String SEND_BACK_REASONS = "officium.send_back.reasons";
    public static final String SUBAGENT = "officium.subagent";
    public static final String INPUT_TOKENS = "gen_ai.usage.input_tokens";
    public static final String OUTPUT_TOKENS = "gen_ai.usage.output_tokens";
    public static final String CACHED_TOKENS = "officium.usage.cached_input_tokens";
    public static final String REASONING_TOKENS = "officium.usage.reasoning_tokens";
    public static final String CACHE_WRITE_5M = "officium.usage.cache_write_5m_tokens";
    public static final String CACHE_WRITE_1H = "officium.usage.cache_write_1h_tokens";
    public static final String COST_USD = "officium.cost.usd";
    public static final String ATTENDED = "officium.attended";
    public static final String SOURCE = "officium.source";

    public static final Set<String> ALLOWED = Set.of(PROJECT_ID, SAMPLE, CARD_KEY, CARD_CATEGORY, CARD_PRIORITY,
            CARD_OUTCOME, REJECTION_REASON, PHASE, PHASE_NEXT, ROLE, MODEL, EFFORT, WORK_PROFILE, ACTOR_KIND,
            SEND_BACK_REASONS, SUBAGENT, INPUT_TOKENS, OUTPUT_TOKENS, CACHED_TOKENS, REASONING_TOKENS,
            CACHE_WRITE_5M, CACHE_WRITE_1H, COST_USD, ATTENDED, SOURCE);

    private TelemetryAttributes() {
    }
}
