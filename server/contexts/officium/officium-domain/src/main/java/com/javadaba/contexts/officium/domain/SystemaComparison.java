package com.javadaba.contexts.officium.domain;

import com.javadaba.contexts.officium.domain.SystemaScore.SubMetric;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Systema's verdict (card://JAVA-1602): two snapshots' domain results compared, advisory only. Pure: it reads
 * what both sides measured and gates nothing. Not measured on either side is never a regression and never 0.
 */
public final class SystemaComparison {

    private SystemaComparison() {
    }

    public enum Verdict {
        REGRESSED, IMPROVED, UNCHANGED, NOT_MEASURED
    }

    /** A finding a collector reported; the id is stable across runs so new and resolved can be told apart. */
    public record Finding(String id, String title, String path, String evidence) {
    }

    /** One domain as one side measured it. */
    public record Side(String domain, Integer score, List<SubMetric> subMetrics, List<Finding> findings) {
    }

    public record MetricVerdict(String id, Verdict verdict, Double baseline, Double sweep) {
    }

    public record DomainVerdict(String domain, Verdict verdict, Integer baselineScore, Integer sweepScore,
            List<MetricVerdict> metrics, List<Finding> newFindings, List<Finding> resolvedFindings) {
    }

    public record Result(List<DomainVerdict> domains) {

        public boolean regressed() {
            return domains.stream().anyMatch(d -> d.verdict() == Verdict.REGRESSED);
        }
    }

    /** Compares by domain over the union of both sides; an unknown domain is refused. */
    public static Result compare(List<Side> baseline, List<Side> sweep) {
        Map<String, Side> before = byDomain(baseline);
        Map<String, Side> after = byDomain(sweep);
        Set<String> domains = new LinkedHashSet<>(before.keySet());
        domains.addAll(after.keySet());
        List<DomainVerdict> out = new ArrayList<>();
        for (String domain : domains) {
            if (!SystemaScore.knownDomain(domain)) {
                throw new IllegalArgumentException("Unknown Systema domain: " + domain);
            }
            out.add(domain(domain, before.get(domain), after.get(domain)));
        }
        return new Result(List.copyOf(out));
    }

    private static DomainVerdict domain(String domain, Side before, Side after) {
        Map<String, Double> b = values(before);
        Map<String, Double> a = values(after);
        Set<String> ids = new LinkedHashSet<>(b.keySet());
        ids.addAll(a.keySet());
        double tolerance = SystemaScore.tolerance(domain);
        List<MetricVerdict> metrics = ids.stream()
                .map(id -> new MetricVerdict(id, judge(b.get(id), a.get(id), SystemaScore.tolerance(domain, id)),
                        b.get(id), a.get(id)))
                .toList();
        Integer bs = before == null ? null : before.score();
        Integer as = after == null ? null : after.score();
        Verdict verdict = judge(bs == null ? null : bs.doubleValue(), as == null ? null : as.doubleValue(), tolerance);
        List<Finding> was = findings(before);
        List<Finding> is = findings(after);
        return new DomainVerdict(domain, verdict, bs, as, metrics, minus(is, was), minus(was, is));
    }

    private static Verdict judge(Double before, Double after, double tolerance) {
        if (before == null || after == null) {
            return Verdict.NOT_MEASURED;
        }
        double drop = before - after;
        if (drop > tolerance) {
            return Verdict.REGRESSED;
        }
        return -drop > tolerance ? Verdict.IMPROVED : Verdict.UNCHANGED;
    }

    private static List<Finding> minus(List<Finding> from, List<Finding> other) {
        Set<String> ids = new LinkedHashSet<>();
        other.forEach(f -> ids.add(f.id()));
        return from.stream().filter(f -> !ids.contains(f.id())).toList();
    }

    private static List<Finding> findings(Side side) {
        return side == null || side.findings() == null ? List.of() : side.findings();
    }

    private static Map<String, Double> values(Side side) {
        Map<String, Double> values = new LinkedHashMap<>();
        if (side != null && side.subMetrics() != null) {
            side.subMetrics().forEach(m -> values.put(m.id(), m.value()));
        }
        return values;
    }

    private static Map<String, Side> byDomain(List<Side> sides) {
        Map<String, Side> map = new LinkedHashMap<>();
        if (sides != null) {
            sides.forEach(s -> map.put(s.domain(), s));
        }
        return map;
    }
}
