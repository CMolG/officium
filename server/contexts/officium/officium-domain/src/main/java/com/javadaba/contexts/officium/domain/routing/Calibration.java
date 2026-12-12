package com.javadaba.contexts.officium.domain.routing;

import java.util.Map;

/**
 * Public benchmarks do not run our prompts or our MCP schemas (card://JAVA-2608). A cell's quality for a model is the
 * benchmark prior blended with what our own runs of that model in that cell achieved:
 * {@code Q_final = (1 - g) Q_ext + g Q_int}, {@code g = N / (N + K)}. With no runs the prior stands; after K runs
 * ours weigh as much as the benchmarks; a penalty the circuit breaker applied pulls the internal rate down.
 *
 * @param priorStrength K, how many of our runs weigh as much as the external prior
 * @param observations per {@code role::mod|model}: first-pass verified runs over all runs, and the penalty applied
 */
public record Calibration(double priorStrength, Map<String, Observed> observations) {

    public static final double DEFAULT_PRIOR_STRENGTH = 50;
    public static final Calibration NONE = new Calibration(DEFAULT_PRIOR_STRENGTH, Map.of());

    /**
     * Our runs of one model in one cell: {@code runs} executions, {@code passed} of them verified on the first pass
     * (unit tests, linters, schema checks, no retry), and {@code penalty} the breaker's subtraction from the rate.
     */
    public record Observed(long runs, long passed, double penalty) {

        public Observed {
            if (runs < 0 || passed < 0 || passed > runs || penalty < 0) {
                throw new IllegalArgumentException("0 <= passed <= runs, penalty >= 0");
            }
        }

        double rate() {
            return runs == 0 ? 0 : Math.max(0, (double) passed / runs - penalty);
        }
    }

    public Calibration {
        if (!(priorStrength > 0)) {
            throw new IllegalArgumentException("K is positive");
        }
        observations = Map.copyOf(observations);
    }

    public static String key(String cell, String model) {
        return cell + "|" + model;
    }

    /** How many of our runs back a model in a cell; 0 for a model never run there (a canary's candidate). */
    public long runs(CellDemand cell, ModelProfile model) {
        Observed o = observations.get(key(cell.key(), model.id()));
        return o == null ? 0 : o.runs();
    }

    /** {@code g = N / (N + K)}. */
    public double weight(long runs) {
        return runs / (runs + priorStrength);
    }

    /** The cell's calibrated quality of {@code model}. */
    public double quality(CellDemand cell, ModelProfile model) {
        double external = cell.quality(model);
        Observed o = observations.get(key(cell.key(), model.id()));
        if (o == null || o.runs() == 0) {
            return external;
        }
        double g = weight(o.runs());
        return (1 - g) * external + g * o.rate();
    }

    /** This calibration with {@code penalty} more subtracted from a cell's model (the breaker's, card://JAVA-2608). */
    public Calibration penalized(String cell, String model, double penalty) {
        var copy = new java.util.HashMap<>(observations);
        Observed o = copy.getOrDefault(key(cell, model), new Observed(0, 0, 0));
        copy.put(key(cell, model), new Observed(o.runs(), o.passed(), o.penalty() + penalty));
        return new Calibration(priorStrength, copy);
    }
}
