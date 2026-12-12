package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.routing.CellDemand;
import com.javadaba.contexts.officium.domain.routing.ModelProfile;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * The routing engine's inputs (card://JAVA-2607): the model registry and the Role x Mod cells, read from their
 * resources when the bean is first used, never in a static initializer (native discipline).
 */
@ApplicationScoped
public class RoutingCatalog {

    static final String REGISTRY = "javadaba/officium/model-registry.json";
    static final String CELLS = "javadaba/officium/routing-cells.json";

    private final List<ModelProfile> models;
    private final List<CellDemand> cells;

    public RoutingCatalog() {
        this(RoutingCatalog::resource);
    }

    RoutingCatalog(Function<String, String> read) {
        this.models = models(read.apply(REGISTRY));
        this.cells = cells(read.apply(CELLS));
    }

    public List<ModelProfile> models() {
        return models;
    }

    public List<CellDemand> cells() {
        return cells;
    }

    /** The shipped cells resource, for a test that brings its own registry. */
    String cellsJson() {
        return resource(CELLS);
    }

    /** The cell for {@code role} and {@code mod}, else the role's default ({@code role::*}). */
    public Optional<CellDemand> cell(String role, String mod) {
        return cells.stream().filter(c -> c.key().equals(role + "::" + mod)).findFirst()
                .or(() -> cells.stream().filter(c -> c.key().equals(role + "::*")).findFirst());
    }

    static List<ModelProfile> models(String json) {
        List<ModelProfile> out = new ArrayList<>();
        for (JsonNode m : tree(json).get("models")) {
            out.add(new ModelProfile(m.get("id").asText(), m.get("provider").asText(), m.get("qCode").asDouble(),
                    m.get("qTool").asDouble(), m.get("qReason").asDouble(), m.get("ttftMs").asDouble(),
                    m.get("tps").asDouble(), m.get("pIn").asDouble(), m.get("pOut").asDouble(),
                    m.path("kThink").asDouble(0),
                    new ModelProfile.Capabilities(m.path("strictJson").asBoolean(false),
                            m.path("tools").asBoolean(false),
                            m.path("maxContext").asInt(0), m.path("promptCaching").asBoolean(false)),
                    m.path("provisional").asBoolean(true)));
        }
        return List.copyOf(out);
    }

    static List<CellDemand> cells(String json) {
        List<CellDemand> out = new ArrayList<>();
        for (JsonNode c : tree(json).get("cells")) {
            JsonNode w = c.get("weights");
            JsonNode r = c.path("requires");
            out.add(new CellDemand(c.get("key").asText(), c.get("tIn").asLong(), c.get("tOut").asLong(),
                    CellDemand.Latency.valueOf(c.get("latency").asText().toUpperCase(Locale.ROOT)),
                    new CellDemand.Weights(w.get("code").asDouble(), w.get("tool").asDouble(),
                            w.get("reason").asDouble()),
                    new CellDemand.Requirements(r.path("strictJson").asBoolean(false), r.path("tools").asBoolean(false),
                            r.path("minContext").asInt(0), r.path("promptCaching").asBoolean(false)),
                    c.get("qMin").asDouble(),
                    CellDemand.Complexity.valueOf(c.get("complexity").asText().toUpperCase(Locale.ROOT))));
        }
        return List.copyOf(out);
    }

    private static JsonNode tree(String json) {
        try {
            return new ObjectMapper().readTree(json);
        } catch (IOException ex) {
            throw new IllegalStateException("A routing resource is not valid JSON", ex);
        }
    }

    private static String resource(String name) {
        try (InputStream in = RoutingCatalog.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("Missing routing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
