package com.javadaba.contexts.officium.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Systema's score formula (card://JAVA-1601): {@code S = clamp(round((sum w_i*m_i + sum flat) * prod mult), 1, 100)}
 * over the MEASURED sub-metrics only, their weights shared out among them. Nothing measured is no score, never 0.
 * Officium recomputes it from the submitted sub-metrics; a client's total is never trusted.
 */
public final class SystemaScore {

    /** Version of the formula and rubric, stored on every snapshot. */
    public static final String FORMULA_VERSION = "4";

    /** Coverage is observed, never a target (ADR 0045): only a drop of more than half a point is a regression. */
    private static final double COVERAGE_TOLERANCE = 0.5;

    /** Known domains and their sub-metric weights. A sub-metric outside this registry is rejected. */
    private static final Map<String, Map<String, Double>> RUBRIC = rubric();

    /** Modifiers a domain registers: the points each is worth, set by Officium, never by a client (card://JAVA-1605). */
    private static final Map<String, Map<String, Double>> MODIFIERS = Map.of("architecture",
            Map.of("package-cycle", -10.0, "archunit-green", 5.0));

    /** A judged sub-metric's own tolerance, in points (the modularity judge spreads 8 over five runs). */
    private static final Map<String, Double> METRIC_TOLERANCE = Map.of("architecture/modularity", 10.0);

    private SystemaScore() {
    }

    /**
     * One sub-metric: a value in 0..100, or null when it was not measured. {@code source} says how it was
     * obtained ("measured", "judged") and {@code evidence} what it rests on; both are optional.
     */
    public record SubMetric(String id, Double value, String source, String evidence) {

        public SubMetric(String id, Double value) {
            this(id, value, null, null);
        }
    }

    /** A modifier: a flat addition (points) and/or a multiplier (1.0 = none). */
    public record Modifier(String id, double flat, double multiplier) {
    }

    /**
     * The largest drop a domain's score may show and still read Unchanged: coverage's half point, otherwise the
     * weighted sum of its sub-metrics' own tolerances, rounded up (architecture: ceil(0.25 * 10) = 3).
     */
    public static double tolerance(String domain) {
        Map<String, Double> weights = RUBRIC.get(domain);
        if (weights == null) {
            throw new IllegalArgumentException("Unknown Systema domain: " + domain);
        }
        if ("coverage".equals(domain)) {
            return COVERAGE_TOLERANCE;
        }
        return Math.ceil(weights.entrySet().stream()
                .mapToDouble(e -> e.getValue() * tolerance(domain, e.getKey())).sum());
    }

    /** The largest drop one sub-metric may show and still read Unchanged: its own, else the domain's default. */
    public static double tolerance(String domain, String metricId) {
        if (!RUBRIC.containsKey(domain)) {
            throw new IllegalArgumentException("Unknown Systema domain: " + domain);
        }
        return "coverage".equals(domain)
                ? COVERAGE_TOLERANCE
                : METRIC_TOLERANCE.getOrDefault(domain + "/" + metricId, 0.0);
    }

    /**
     * The modifiers a domain counts. For a domain with a registry the client sends an id and a count (in
     * {@code flat}) and Officium sets the points; an id outside the registry is refused. Other domains pass through.
     */
    public static List<Modifier> resolve(String domain, List<Modifier> submitted) {
        Map<String, Double> registry = MODIFIERS.get(domain);
        if (registry == null) {
            return submitted;
        }
        return submitted.stream().map(m -> {
            Double points = registry.get(m.id());
            if (points == null) {
                throw new IllegalArgumentException("Unknown modifier " + m.id() + " for domain " + domain);
            }
            return new Modifier(m.id(), points * Math.max(0, Math.floor(m.flat())), 1);
        }).toList();
    }

    public static boolean knownDomain(String domain) {
        return RUBRIC.containsKey(domain);
    }

    /** The score of a domain, or empty when nothing was measured. */
    public static OptionalInt compute(String domain, List<SubMetric> subMetrics, List<Modifier> modifiers) {
        Map<String, Double> weights = RUBRIC.get(domain);
        if (weights == null) {
            throw new IllegalArgumentException("Unknown Systema domain: " + domain);
        }
        double weighted = 0;
        double weightSum = 0;
        for (SubMetric metric : subMetrics) {
            Double weight = weights.get(metric.id());
            if (weight == null) {
                throw new IllegalArgumentException("Unknown sub-metric " + metric.id() + " for domain " + domain);
            }
            if (metric.value() == null) {
                continue;
            }
            if (metric.value() < 0 || metric.value() > 100) {
                throw new IllegalArgumentException("Sub-metric " + metric.id() + " is outside 0..100");
            }
            weighted += weight * metric.value();
            weightSum += weight;
        }
        if (weightSum == 0) {
            return OptionalInt.empty();
        }
        double base = weighted / weightSum;
        double multiplier = 1;
        for (Modifier modifier : modifiers) {
            base += modifier.flat();
            multiplier *= modifier.multiplier();
        }
        long rounded = Math.round(base * multiplier);
        return OptionalInt.of((int) Math.max(1, Math.min(100, rounded)));
    }

    private static Map<String, Map<String, Double>> rubric() {
        Map<String, Map<String, Double>> rubric = new LinkedHashMap<>();
        rubric.put("tests", Map.of("pass-rate", 0.7, "suites-green", 0.3));
        rubric.put("coverage", Map.of("line", 0.5, "branch", 0.5));
        rubric.put("architecture",
                Map.of("pattern-layer", 0.3, "modularity", 0.25, "complexity", 0.25, "code-health", 0.2));
        rubric.put("design", Map.of("design-system-adoption", 0.4, "feedback-states", 0.3, "accessibility", 0.3));
        rubric.put("marketing", Map.of("discoverability", 0.4, "value-clarity", 0.3, "conversion", 0.3));
        rubric.put("operations", Map.of("pipeline", 0.4, "observability", 0.3, "delivery", 0.3));
        rubric.put("security", Map.of("advisories", 0.3, "secrets", 0.3, "access-control", 0.2, "edge-policy", 0.2));
        return Map.copyOf(rubric);
    }
}
