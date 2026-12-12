package com.javadaba.contexts.officium.domain;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * One provider's line of the value report (card://JAVA-2230). Its fee is divided by the cards delivered that this
 * provider worked on, never by every card. A provider with no price has fee 0 and no ratios: the report shows its
 * hours and tokens and never invents a cost per card. {@code unpricedRows} counts rows whose model has no price.
 */
public record ProviderFigures(String provider, int delivered, double hours, long tokens, double apiValue,
        int unpricedRows, double fee, Double costPerDeliveredCard, Double valuePerDollar) {

    /** The provider a row names; a row written before providers is Claude Code's. */
    public static String providerOf(String provider) {
        return provider == null || provider.isBlank() ? Provider.CLAUDE_CODE : provider;
    }

    /** One line per provider that has rows, in provider order. {@code fees} holds only the providers with a price. */
    static List<ProviderFigures> of(List<ValueFigures.Row> rows, Set<UUID> deliveredIds, ModelPrices prices,
            Map<String, Double> fees) {
        Map<String, List<ValueFigures.Row>> byProvider = rows.stream()
                .collect(Collectors.groupingBy(r -> providerOf(r.provider()), TreeMap::new, Collectors.toList()));
        return byProvider.entrySet().stream().map(e -> line(e.getKey(), e.getValue(), deliveredIds, prices,
                fees.get(e.getKey()))).toList();
    }

    private static ProviderFigures line(String provider, List<ValueFigures.Row> rows, Set<UUID> deliveredIds,
            ModelPrices prices, Double price) {
        int delivered = (int) rows.stream().map(ValueFigures.Row::cardId).filter(id -> id != null)
                .filter(deliveredIds::contains).distinct().count();
        ValueFigures.Pricing pricing = ValueFigures.price(rows, prices);
        double hours = rows.stream().mapToDouble(ValueFigures::agentHours).sum();
        Double perCard = price != null && delivered > 0 ? price / delivered : null;
        Double perDollar = price != null && price > 0 ? pricing.value() / price : null;
        return new ProviderFigures(provider, delivered, hours, ValueFigures.tokensOf(rows), pricing.value(),
                pricing.unpricedRows(), price == null ? 0 : price, perCard, perDollar);
    }
}
