package com.javadaba.contexts.officium.domain;

/** An optional phase exit requirement, selected by exactly one category or signal. */
public record CapabilityRule(String name, String phase, String category, String signal, String capability) {
    public CapabilityRule {
        if (name == null || name.isBlank() || name.length() > 120) {
            throw invalid("name", "Use 1 to 120 characters");
        }
        name = name.strip();
        try {
            Phase.fromWire(phase);
        } catch (RuntimeException ex) {
            throw invalid("phase", "Choose a phase");
        }
        if ((category == null) == (signal == null)) {
            throw invalid("selector", "Choose one category or signal");
        }
        try {
            if (category != null) {
                Category.fromWire(category);
            }
            if (signal != null) {
                Signal.fromWire(signal);
            }
        } catch (RuntimeException ex) {
            throw invalid("selector", "Choose a known category or signal");
        }
        if (capability == null || capability.isBlank()) {
            throw invalid("capability", "Choose a catalog capability");
        }
    }

    public boolean matches(Card card) {
        return Phase.of(card.status()).map(p -> p.wire().equals(phase)).orElse(false)
                && (category != null
                        ? card.category() != null && card.category().wire().equals(category)
                        : card.signals().stream().anyMatch(s -> s.wire().equals(signal)));
    }

    public static OfficiumException invalid(String field, String detail) {
        return new OfficiumException("capability_rule_invalid", field + ": " + detail, 422);
    }
}
