package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.LongPromptRates;
import com.javadaba.contexts.officium.domain.ModelPrice;
import com.javadaba.contexts.officium.domain.ModelPrices;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The versioned price table the value report prices usage with (card://JAVA-1047), read from its resource when the
 * bean is first used, never in a static initializer (native discipline). The file is the one place prices live: a
 * new version of a model is a new row, never an edit of an old one.
 */
@ApplicationScoped
public class ModelPriceTable {

    static final String RESOURCE = "javadaba/officium/model-prices.json";

    private final ModelPrices prices;

    public ModelPriceTable() {
        this(ModelPriceTable::read);
    }

    ModelPriceTable(Reader reader) {
        this.prices = parse(reader.read());
    }

    public ModelPrices prices() {
        return prices;
    }

    /** The table a JSON document describes: {@code {"prices": [{model, from, inputPerMillion, ...}]}}. */
    static ModelPrices parse(String json) {
        try {
            JsonNode rows = new ObjectMapper().readTree(json).get("prices");
            List<ModelPrice> prices = new ArrayList<>();
            for (JsonNode row : rows) {
                Map<String, Double> writes = writes(row);
                prices.add(new ModelPrice(row.get("model").asText(), LocalDate.parse(row.get("from").asText()),
                        row.get("inputPerMillion").asDouble(), bucket(writes, "5m"),
                        bucket(writes, "1h"), row.get("cacheReadPerMillion").asDouble(),
                        row.get("outputPerMillion").asDouble(), row.get("source").asText(),
                        LocalDate.parse(row.get("checkedOn").asText()), longPrompt(row),
                        row.hasNonNull("serviceTier") ? row.get("serviceTier").asText() : ModelPrice.STANDARD,
                        writes));
            }
            return new ModelPrices(prices);
        } catch (IOException ex) {
            throw new IllegalStateException("The model price table is not valid JSON", ex);
        }
    }

    /** The named cache-write buckets of a row or its long-prompt rates: {@code cacheWrites}, else the legacy pair. */
    private static Map<String, Double> writes(JsonNode node) {
        Map<String, Double> writes = new LinkedHashMap<>();
        JsonNode named = node.get("cacheWrites");
        if (named != null && !named.isNull()) {
            named.fields().forEachRemaining(e -> writes.put(e.getKey(), e.getValue().asDouble()));
        } else {
            writes.put("5m", node.get("cacheWrite5mPerMillion").asDouble());
            writes.put("1h", node.get("cacheWrite1hPerMillion").asDouble());
        }
        return writes;
    }

    /** The rate of a bucket the usage wire carries, or NaN when the row does not bill it (JAVA-2863). */
    private static double bucket(Map<String, Double> writes, String name) {
        return writes.getOrDefault(name, Double.NaN);
    }

    /**
     * The optional long-prompt rates of a row, with the threshold the reporter must have split at: the price is
     * chosen by it, so a usage split elsewhere is left unpriced rather than priced wrong (JAVA-2863).
     */
    private static LongPromptRates longPrompt(JsonNode row) {
        JsonNode rates = row.get("longPrompt");
        if (rates == null || rates.isNull()) {
            return null;
        }
        long above = rates.get("aboveTokens").asLong();
        if (above <= 0) {
            throw new IllegalStateException("The long-prompt threshold of " + row.get("model").asText()
                    + " must be a positive number of tokens");
        }
        Map<String, Double> writes = writes(rates);
        return new LongPromptRates(above, rates.get("inputPerMillion").asDouble(),
                bucket(writes, "5m"), bucket(writes, "1h"),
                rates.get("cacheReadPerMillion").asDouble(), rates.get("outputPerMillion").asDouble(), writes);
    }

    /** Reads the resource; a seam so a test can hand in its own table. */
    interface Reader {
        String read();
    }

    private static String read() {
        try (InputStream in = ModelPriceTable.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("The model price table is missing from the classpath: " + RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Unable to read " + RESOURCE, ex);
        }
    }
}
