package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.DocIconRules;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads {@code doc-iconography.json} (JAVA-1767, {@code doc://contracts/doc-iconography}) into {@link DocIconRules}.
 * Eager, so an invalid file stops the API at boot; the file is read when the bean is built, never in a static
 * initializer (invariant 8).
 */
@Startup
@ApplicationScoped
public class DocIconRulesLoader {

    static final String RESOURCE = "javadaba/officium/doc-iconography.json";

    private static final TypeReference<Map<String, String>> STRINGS = new TypeReference<>() {
    };

    private final DocIconRules rules;

    @Inject
    public DocIconRulesLoader(ObjectMapper mapper) {
        try (InputStream in = DocIconRulesLoader.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("The icon rules are missing from the classpath: " + RESOURCE);
            }
            this.rules = parse(mapper, mapper.readTree(in));
        } catch (IOException ex) {
            throw new UncheckedIOException("Unable to read " + RESOURCE, ex);
        }
    }

    /** Parses and validates a rules document; the constructor of {@link DocIconRules} refuses an invalid one. */
    static DocIconRules parse(ObjectMapper mapper, JsonNode root) {
        Map<String, Map<String, String>> cultures = new LinkedHashMap<>();
        root.get("cultures").fields()
                .forEachRemaining(e -> cultures.put(e.getKey(), mapper.convertValue(e.getValue(), STRINGS)));
        Map<String, DocIconRules.Rule> collections = new LinkedHashMap<>();
        root.get("collections").fields().forEachRemaining(e -> collections.put(e.getKey(),
                new DocIconRules.Rule(e.getValue().get("icon").asText(), e.getValue().get("role").asText())));
        return new DocIconRules(root.get("defaultCulture").asText(), mapper.convertValue(root.get("roles"), STRINGS),
                cultures, collections, mapper.convertValue(root.get("types"), STRINGS),
                mapper.convertValue(root.get("statuses"), STRINGS), mapper.convertValue(root.get("tags"), STRINGS));
    }

    public DocIconRules rules() {
        return rules;
    }
}
