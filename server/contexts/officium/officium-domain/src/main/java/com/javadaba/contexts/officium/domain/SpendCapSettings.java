package com.javadaba.contexts.officium.domain;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * A project's spend caps (card://JAVA-2157): off unless {@code enabled}, with a default cap per card category and, on a
 * card, an override. Spend is always API-equivalent dollars; in the {@code quota-share} unit a cap is a percentage of
 * {@code quotaUsd}, the API-equivalent value of one plan period. No setting reads as {@link #OFF}.
 */
public record SpendCapSettings(boolean enabled, Unit unit, Double quotaUsd, Map<String, Double> defaults) {

    public static final SpendCapSettings OFF = new SpendCapSettings(false, Unit.USD, null, Map.of());

    public enum Unit {
        USD, QUOTA_SHARE;

        public String wire() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        public static Unit fromWire(String value) {
            for (Unit unit : values()) {
                if (unit.wire().equals(value)) {
                    return unit;
                }
            }
            throw OfficiumException.badRequest("spend_cap_unit_invalid", "The cost unit is \"usd\" or \"quota-share\"");
        }
    }

    /** What the cap decision says about a card's total spend. */
    public enum Verdict {
        /** No cap in force, or the spend is below it. */
        WITHIN,
        /** At or past the cap: the card stops. */
        STOP
    }

    public SpendCapSettings {
        Objects.requireNonNull(unit, "unit");
        defaults = defaults == null ? Map.of() : Map.copyOf(defaults);
        if (unit == Unit.QUOTA_SHARE && enabled && (quotaUsd == null || quotaUsd <= 0)) {
            throw OfficiumException.badRequest("spend_cap_quota_required",
                    "The quota-share unit needs quotaUsd, the API-equivalent value of one plan period");
        }
        defaults.forEach((category, amount) -> {
            if (amount == null || amount <= 0) {
                throw OfficiumException.badRequest("spend_cap_amount_invalid",
                        "The cap for " + category + " must be above zero");
            }
        });
    }

    /** The cap in force for a card, in this setting's unit: the card's override, else its category's default. */
    public OptionalDouble capFor(String category, Double override) {
        if (!enabled) {
            return OptionalDouble.empty();
        }
        if (override != null) {
            return OptionalDouble.of(override);
        }
        Double fallback = defaults.get(category);
        return fallback == null ? OptionalDouble.empty() : OptionalDouble.of(fallback);
    }

    /** The spend, in this setting's unit: dollars, or percent of the quota. */
    public double inUnit(double spentUsd) {
        return unit == Unit.QUOTA_SHARE ? spentUsd / quotaUsd * 100.0 : spentUsd;
    }

    /** Stops at or past the cap; with no cap in force nothing ever stops. */
    public Verdict decide(String category, Double override, double spentUsd) {
        OptionalDouble cap = capFor(category, override);
        return cap.isPresent() && inUnit(spentUsd) >= cap.getAsDouble() ? Verdict.STOP : Verdict.WITHIN;
    }
}
