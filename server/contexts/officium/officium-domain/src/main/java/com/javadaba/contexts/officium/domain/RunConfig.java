package com.javadaba.contexts.officium.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The provider, model and effort an agent works a card with (JAVA-915, JAVA-2227). The provider defaults to
 * {@code claude-code}, so a config stored before providers keeps meaning what it meant. The model is the id the
 * provider takes ({@code claude-opus-5-5} for {@code claude --model}); any well-formed id is accepted, so a new model
 * needs no deploy. The effort is {@code null} only for a provider with no effort control; that, and the provider
 * list, are checked against the catalog at the write boundary ({@link ProviderCatalog#validate}), never when a
 * stored config is read.
 */
public record RunConfig(String provider, String model, Effort effort) {

    private static final Pattern MODEL = Pattern.compile("^[a-z0-9]+([.-][a-z0-9]+)*$");
    private static final int MAX_MODEL = 64;

    public RunConfig {
        provider = provider == null ? Provider.CLAUDE_CODE : provider;
        if (model == null || model.length() > MAX_MODEL || !MODEL.matcher(model).matches()) {
            throw OfficiumException.badRequest("invalid_role_matrix",
                    "A model is a lower-case id such as \"claude-sonnet-5-5\", not: " + model);
        }
    }

    /** A Claude Code config. */
    public RunConfig(String model, Effort effort) {
        this(Provider.CLAUDE_CODE, model, effort);
    }

    public static RunConfig of(String model, String effort) {
        return new RunConfig(model, Effort.fromWire(effort));
    }

    /** Read from a wire object {@code {provider?, model, effort}}; anything else is {@code 400 invalid_role_matrix}. */
    static RunConfig fromWire(Object wire) {
        if (!(wire instanceof Map<?, ?> fields)) {
            throw OfficiumException.badRequest("invalid_role_matrix", "A run config is {provider, model, effort}");
        }
        String effort = text(fields.get("effort"));
        return new RunConfig(text(fields.get("provider")), text(fields.get("model")),
                effort == null ? null : Effort.fromWire(effort));
    }

    private static String text(Object value) {
        return value instanceof String s ? s : null;
    }

    public Map<String, String> toWire() {
        Map<String, String> wire = new LinkedHashMap<>();
        wire.put("provider", provider);
        wire.put("model", model);
        wire.put("effort", effort == null ? null : effort.wire());
        return wire;
    }
}
