package com.javadaba.contexts.officium.domain;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The versioned price table the value report prices usage with (card://JAVA-1047). A model with no
 * row at the date of the usage is unpriced: it is listed as such, never guessed from a neighbour.
 */
public record ModelPrices(List<ModelPrice> rows) {

    public ModelPrices {
        rows = List.copyOf(rows);
    }

    /** The standard-tier version of {@code model} in force on {@code date}: the latest one that started by then. */
    public Optional<ModelPrice> priceAt(String model, LocalDate date) {
        return priceAt(model, ModelPrice.STANDARD, date);
    }

    /** The version of {@code model} at the named tier in force on {@code date}. */
    public Optional<ModelPrice> priceAt(String model, String tier, LocalDate date) {
        return rows.stream()
                .filter(p -> p.model().equals(model) && p.serviceTier().equals(tier) && !p.from().isAfter(date))
                .max(Comparator.comparing(ModelPrice::from));
    }

    /**
     * The price tier a reporter's service tier means (JAVA-2863): none, {@code default} and {@code auto} are
     * standard, {@code priority} and {@code fast} are priority, and any other (flex included) has no price.
     */
    static Optional<String> tierOf(String serviceTier) {
        if (serviceTier == null) {
            return Optional.of(ModelPrice.STANDARD);
        }
        return switch (serviceTier.toLowerCase(java.util.Locale.ROOT)) {
            case "default", "auto", "standard" -> Optional.of(ModelPrice.STANDARD);
            case "priority", "fast" -> Optional.of("priority");
            default -> Optional.empty();
        };
    }

    /**
     * The API-equivalent cost of {@code usage} on {@code date}, or empty when it cannot be valued: the model has no
     * row then at the usage's tier, the threshold its long part was split at is not the row's (an unrecorded one
     * counts as Claude's 100,000 for a Claude model only), or it holds cache writes the row has no bucket for.
     */
    public OptionalDouble apiCost(String model, TokenUsage usage, LocalDate date) {
        Optional<ModelPrice> price = tierOf(usage.serviceTier()).flatMap(tier -> priceAt(model, tier, date));
        if (price.isEmpty() || !price.get().canPrice(usage)) {
            return OptionalDouble.empty();
        }
        LongPromptRates rates = price.get().longPrompt();
        if (rates != null) {
            Long recorded = usage.longPromptAbove();
            if (recorded == null && model != null && model.startsWith("claude-")) {
                recorded = LongPrompt.ABOVE_TOKENS;
            }
            if (recorded == null || recorded != rates.aboveTokens()) {
                return OptionalDouble.empty();
            }
        }
        return OptionalDouble.of(price.get().costOf(usage));
    }
}
