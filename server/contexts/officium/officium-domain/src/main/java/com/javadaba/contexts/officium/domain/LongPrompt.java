package com.javadaba.contexts.officium.domain;

/**
 * The part of a usage spent by calls whose prompt was longer than {@link #ABOVE_TOKENS} tokens (card://JAVA-1844).
 * Some models bill those calls at a higher rate, and the server only receives per-track sums, so the reporter
 * (the usage hook) splits them out by call. Every count is a part of the same count in the whole usage: a split
 * may hand a part more long tokens than its total (the remainder goes to the last part), so the rule is checked at
 * the REST boundary and the pricing clamps.
 */
public record LongPrompt(long tokensIn, long cachedTokensIn, long tokensOut, long cacheWrite5mTokens,
        long cacheWrite1hTokens) {

    /** A prompt (input + cache writes + cache reads) over this many tokens is a long one. */
    public static final long ABOVE_TOKENS = 100_000;

    public static final LongPrompt ZERO = new LongPrompt(0, 0, 0, 0, 0);

    public LongPrompt {
        if (tokensIn < 0 || cachedTokensIn < 0 || tokensOut < 0 || cacheWrite5mTokens < 0
                || cacheWrite1hTokens < 0) {
            throw new IllegalArgumentException("token counts cannot be negative");
        }
    }

    public LongPrompt plus(LongPrompt other) {
        return new LongPrompt(tokensIn + other.tokensIn, cachedTokensIn + other.cachedTokensIn,
                tokensOut + other.tokensOut, cacheWrite5mTokens + other.cacheWrite5mTokens,
                cacheWrite1hTokens + other.cacheWrite1hTokens);
    }

    public LongPrompt minus(LongPrompt other) {
        return new LongPrompt(tokensIn - other.tokensIn, cachedTokensIn - other.cachedTokensIn,
                tokensOut - other.tokensOut, cacheWrite5mTokens - other.cacheWrite5mTokens,
                cacheWrite1hTokens - other.cacheWrite1hTokens);
    }

    /** This split scaled by {@code share} (0..1), rounded down, like {@link TokenUsage#scaled}. */
    public LongPrompt scaled(double share) {
        return new LongPrompt((long) (tokensIn * share), (long) (cachedTokensIn * share),
                (long) (tokensOut * share), (long) (cacheWrite5mTokens * share),
                (long) (cacheWrite1hTokens * share));
    }

    public boolean isZero() {
        return tokensIn == 0 && cachedTokensIn == 0 && tokensOut == 0 && cacheWrite5mTokens == 0
                && cacheWrite1hTokens == 0;
    }
}
