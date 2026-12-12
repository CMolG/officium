package com.javadaba.contexts.officium.domain;

import java.util.Map;

/**
 * The rates a model bills for calls whose prompt is over {@code aboveTokens} tokens (card://JAVA-1844, JAVA-2863),
 * in USD per million tokens, with the same meaning as the base rates of {@link ModelPrice}. Only a model whose
 * provider prices long prompts apart has them. A cache-write bucket the provider does not bill is NaN: a usage
 * with writes in it cannot be priced. {@code cacheWrites} holds every named bucket the row carries.
 */
public record LongPromptRates(long aboveTokens, double inputPerMillion, double cacheWrite5mPerMillion,
        double cacheWrite1hPerMillion, double cacheReadPerMillion, double outputPerMillion,
        Map<String, Double> cacheWrites) {

    public LongPromptRates(double inputPerMillion, double cacheWrite5mPerMillion, double cacheWrite1hPerMillion,
            double cacheReadPerMillion, double outputPerMillion) {
        this(LongPrompt.ABOVE_TOKENS, inputPerMillion, cacheWrite5mPerMillion, cacheWrite1hPerMillion,
                cacheReadPerMillion, outputPerMillion, Map.of());
    }

    public LongPromptRates {
        if (aboveTokens <= 0) {
            throw new IllegalArgumentException("the long-prompt threshold must be positive");
        }
        if (inputPerMillion < 0 || cacheWrite5mPerMillion < 0 || cacheWrite1hPerMillion < 0
                || cacheReadPerMillion < 0 || outputPerMillion < 0) {
            throw new IllegalArgumentException("prices cannot be negative");
        }
        cacheWrites = cacheWrites == null ? Map.of() : Map.copyOf(cacheWrites);
    }
}
