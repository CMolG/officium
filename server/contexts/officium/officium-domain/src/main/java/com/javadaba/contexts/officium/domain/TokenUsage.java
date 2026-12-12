package com.javadaba.contexts.officium.domain;

/**
 * The tokens a model spent (JAVA-245). {@code tokensIn} is input read at full price (fresh input and
 * cache writes), {@code cachedTokensIn} input read from the prompt cache, {@code tokensOut} everything
 * generated, and {@code reasoningTokens} the part of {@code tokensOut} spent thinking -- a subset, not
 * an addend. {@code cacheWrite5mTokens} and {@code cacheWrite1hTokens} are the two TTL buckets of the
 * cache writes, parts of {@code tokensIn} too (JAVA-1777): a split may hand a part more writes than its
 * input, so the rule is checked at the REST boundary and fresh input is clamped when priced.
 * {@code longPrompt} is the part spent by calls with a prompt over {@link LongPrompt#ABOVE_TOKENS}
 * (JAVA-1844), a part of the same counts. {@code serviceTier} is the provider's service tier as the reporter read
 * it (null: none reported) and {@code longPromptAbove} the threshold the reporter split the long part at
 * (null: not recorded, so only Claude's historical 100,000 may be assumed); the price picks its row by them
 * (JAVA-2863).
 */
public record TokenUsage(long tokensIn, long cachedTokensIn, long reasoningTokens, long tokensOut,
        long cacheWrite5mTokens, long cacheWrite1hTokens, LongPrompt longPrompt, String serviceTier,
        Long longPromptAbove) {

    public static final TokenUsage ZERO = new TokenUsage(0, 0, 0, 0);

    public TokenUsage(long tokensIn, long cachedTokensIn, long reasoningTokens, long tokensOut) {
        this(tokensIn, cachedTokensIn, reasoningTokens, tokensOut, 0, 0, LongPrompt.ZERO);
    }

    public TokenUsage(long tokensIn, long cachedTokensIn, long reasoningTokens, long tokensOut,
            long cacheWrite5mTokens, long cacheWrite1hTokens, LongPrompt longPrompt) {
        this(tokensIn, cachedTokensIn, reasoningTokens, tokensOut, cacheWrite5mTokens, cacheWrite1hTokens, longPrompt,
                null, null);
    }

    public TokenUsage(long tokensIn, long cachedTokensIn, long reasoningTokens, long tokensOut,
            long cacheWrite5mTokens, long cacheWrite1hTokens) {
        this(tokensIn, cachedTokensIn, reasoningTokens, tokensOut, cacheWrite5mTokens, cacheWrite1hTokens,
                LongPrompt.ZERO);
    }

    public TokenUsage {
        if (tokensIn < 0 || cachedTokensIn < 0 || reasoningTokens < 0 || tokensOut < 0
                || cacheWrite5mTokens < 0 || cacheWrite1hTokens < 0) {
            throw new IllegalArgumentException("token counts cannot be negative");
        }
        longPrompt = longPrompt == null ? LongPrompt.ZERO : longPrompt;
        serviceTier = serviceTier == null || serviceTier.isBlank() ? null : serviceTier.trim();
        if (longPromptAbove != null && longPromptAbove <= 0) {
            throw new IllegalArgumentException("the long-prompt threshold must be positive");
        }
    }

    /** The same counts with the tier and threshold the reporter recorded. */
    public TokenUsage withContext(String tier, Long above) {
        return new TokenUsage(tokensIn, cachedTokensIn, reasoningTokens, tokensOut, cacheWrite5mTokens,
                cacheWrite1hTokens, longPrompt, tier, above);
    }

    public TokenUsage plus(TokenUsage other) {
        return new TokenUsage(tokensIn + other.tokensIn, cachedTokensIn + other.cachedTokensIn,
                reasoningTokens + other.reasoningTokens, tokensOut + other.tokensOut,
                cacheWrite5mTokens + other.cacheWrite5mTokens, cacheWrite1hTokens + other.cacheWrite1hTokens,
                longPrompt.plus(other.longPrompt),
                java.util.Objects.equals(serviceTier, other.serviceTier) ? serviceTier : null,
                java.util.Objects.equals(longPromptAbove, other.longPromptAbove) ? longPromptAbove : null);
    }

    public TokenUsage minus(TokenUsage other) {
        return new TokenUsage(tokensIn - other.tokensIn, cachedTokensIn - other.cachedTokensIn,
                reasoningTokens - other.reasoningTokens, tokensOut - other.tokensOut,
                cacheWrite5mTokens - other.cacheWrite5mTokens, cacheWrite1hTokens - other.cacheWrite1hTokens,
                longPrompt.minus(other.longPrompt), serviceTier, longPromptAbove);
    }

    /** This usage scaled by {@code share} (0..1), rounded down: whoever splits it hands the remainder
     *  to the last part, so the parts always add up to the whole. */
    public TokenUsage scaled(double share) {
        return new TokenUsage((long) (tokensIn * share), (long) (cachedTokensIn * share),
                (long) (reasoningTokens * share), (long) (tokensOut * share),
                (long) (cacheWrite5mTokens * share), (long) (cacheWrite1hTokens * share),
                longPrompt.scaled(share), serviceTier, longPromptAbove);
    }

    public boolean isZero() {
        return tokensIn == 0 && cachedTokensIn == 0 && reasoningTokens == 0 && tokensOut == 0
                && cacheWrite5mTokens == 0 && cacheWrite1hTokens == 0 && longPrompt.isZero();
    }
}
