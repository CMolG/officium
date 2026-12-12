package com.javadaba.contexts.officium.domain;

import java.time.LocalDate;
import java.util.Map;

/**
 * One version of a model's published API price (card://JAVA-1047), in USD per million tokens, in
 * force from {@code from} until the next version of the same model starts. {@code source} says where
 * the figures were read and {@code checkedOn} when, so a stale row is visible rather than trusted.
 *
 * <p>Cache writes carry their own rate per TTL bucket (JAVA-1777), so the 5-minute and the 1-hour write
 * are priced as the provider bills them, not as input. A model whose provider bills prompts over
 * {@link LongPrompt#ABOVE_TOKENS} tokens apart carries {@code longPrompt} rates (JAVA-1844); the others
 * have none and every call is priced at the base rates.
 */
public record ModelPrice(String model, LocalDate from, double inputPerMillion, double cacheWrite5mPerMillion,
        double cacheWrite1hPerMillion, double cacheReadPerMillion, double outputPerMillion, String source,
        LocalDate checkedOn, LongPromptRates longPrompt, String serviceTier, Map<String, Double> cacheWrites) {

    public static final String STANDARD = "standard";

    public ModelPrice(String model, LocalDate from, double inputPerMillion, double cacheWrite5mPerMillion,
            double cacheWrite1hPerMillion, double cacheReadPerMillion, double outputPerMillion, String source,
            LocalDate checkedOn, LongPromptRates longPrompt) {
        this(model, from, inputPerMillion, cacheWrite5mPerMillion, cacheWrite1hPerMillion, cacheReadPerMillion,
                outputPerMillion, source, checkedOn, longPrompt, STANDARD, Map.of());
    }

    public ModelPrice(String model, LocalDate from, double inputPerMillion, double cacheWrite5mPerMillion,
            double cacheWrite1hPerMillion, double cacheReadPerMillion, double outputPerMillion, String source,
            LocalDate checkedOn) {
        this(model, from, inputPerMillion, cacheWrite5mPerMillion, cacheWrite1hPerMillion, cacheReadPerMillion,
                outputPerMillion, source, checkedOn, null);
    }

    public ModelPrice {
        if (model == null || model.isBlank() || from == null) {
            throw new IllegalArgumentException("a price needs a model and the date it starts");
        }
        if (inputPerMillion < 0 || cacheWrite5mPerMillion < 0 || cacheWrite1hPerMillion < 0
                || cacheReadPerMillion < 0 || outputPerMillion < 0) {
            throw new IllegalArgumentException("prices cannot be negative");
        }
        serviceTier = serviceTier == null || serviceTier.isBlank() ? STANDARD : serviceTier;
        cacheWrites = cacheWrites == null ? Map.of() : Map.copyOf(cacheWrites);
    }

    /**
     * Whether this row can value the usage: every cache write it holds sits in a bucket the row bills (a bucket
     * the provider does not bill is NaN), in the short part and in the long part (JAVA-2863).
     */
    public boolean canPrice(TokenUsage usage) {
        LongPrompt split = usage.longPrompt();
        boolean long5m = split.cacheWrite5mTokens() > 0 && longPrompt != null;
        boolean long1h = split.cacheWrite1hTokens() > 0 && longPrompt != null;
        return !(usage.cacheWrite5mTokens() > 0 && Double.isNaN(cacheWrite5mPerMillion))
                && !(usage.cacheWrite1hTokens() > 0 && Double.isNaN(cacheWrite1hPerMillion))
                && !(long5m && Double.isNaN(longPrompt.cacheWrite5mPerMillion()))
                && !(long1h && Double.isNaN(longPrompt.cacheWrite1hPerMillion()));
    }

    /**
     * The API-equivalent cost of a usage at these prices: its short part at the base rates plus its long-prompt
     * part at the long rates (the base rates when the row has none). Each long count is clamped to its total, since
     * a split can hand a part more than it holds (JAVA-1844).
     */
    public double costOf(TokenUsage usage) {
        LongPrompt split = usage.longPrompt();
        LongPrompt longPart = new LongPrompt(Math.min(split.tokensIn(), usage.tokensIn()),
                Math.min(split.cachedTokensIn(), usage.cachedTokensIn()),
                Math.min(split.tokensOut(), usage.tokensOut()),
                Math.min(split.cacheWrite5mTokens(), usage.cacheWrite5mTokens()),
                Math.min(split.cacheWrite1hTokens(), usage.cacheWrite1hTokens()));
        TokenUsage shortPart = new TokenUsage(usage.tokensIn() - longPart.tokensIn(),
                usage.cachedTokensIn() - longPart.cachedTokensIn(), 0, usage.tokensOut() - longPart.tokensOut(),
                usage.cacheWrite5mTokens() - longPart.cacheWrite5mTokens(),
                usage.cacheWrite1hTokens() - longPart.cacheWrite1hTokens());
        LongPromptRates rates = longPrompt != null
                ? longPrompt
                : new LongPromptRates(inputPerMillion, cacheWrite5mPerMillion, cacheWrite1hPerMillion,
                        cacheReadPerMillion, outputPerMillion);
        return priced(shortPart.tokensIn(), shortPart.cacheWrite5mTokens(), shortPart.cacheWrite1hTokens(),
                shortPart.cachedTokensIn(), shortPart.tokensOut(), inputPerMillion, cacheWrite5mPerMillion,
                cacheWrite1hPerMillion, cacheReadPerMillion, outputPerMillion)
                + priced(longPart.tokensIn(), longPart.cacheWrite5mTokens(), longPart.cacheWrite1hTokens(),
                        longPart.cachedTokensIn(), longPart.tokensOut(), rates.inputPerMillion(),
                        rates.cacheWrite5mPerMillion(), rates.cacheWrite1hPerMillion(), rates.cacheReadPerMillion(),
                        rates.outputPerMillion());
    }

    /** The cache writes are parts of {@code tokensIn}, so fresh input is what is left of it, never negative (JAVA-1777). */
    private static double priced(long tokensIn, long write5m, long write1h, long cached, long out, double input,
            double rate5m, double rate1h, double cacheRead, double output) {
        long fresh = Math.max(0, tokensIn - write5m - write1h);
        return (fresh * input + billed(write5m, rate5m) + billed(write1h, rate1h) + cached * cacheRead + out * output)
                / 1_000_000d;
    }

    /** Tokens times a rate, zero when there are none, so a bucket the row does not bill (NaN) stays out. */
    private static double billed(long tokens, double rate) {
        return tokens == 0 ? 0 : tokens * rate;
    }
}
