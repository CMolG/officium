import type { SuiteTrend, SuiteTrendPoint } from "./test-history-types";

/**
 * The in-memory backend's copy of the API's `SuiteTrend` (officium-api.md §8.12), so the demo and
 * the e2e specs answer what the server would. The thresholds are the contract's, not a choice here.
 */
export const TREND_WINDOW = 10;
export const TREND_MIN_HISTORY = 5;
export const TREND_RATIO_PERCENT = 125;
export const TREND_MIN_DELTA_SECONDS = 10;

/** `points` newest first; `first` is the suite's oldest passing, not carried point ever recorded. */
export function suiteTrend(suite: string, points: SuiteTrendPoint[], first: SuiteTrendPoint | null = null): SuiteTrend {
  const latest = points[0] ?? null;
  const tier = points.find((point) => point.tier)?.tier ?? null;
  const measurable = points.filter((point) => point.ok && !point.carried);
  const base = { suite, latest, points, tier, first };
  if (measurable.length === 0) return { ...base, median: null, growing: false, budgetSeconds: null, rule: "median" };
  const measured = measurable[0];
  // The memory backend does not record the run's machine share, so the machine alone is the basis.
  const before = measurable.slice(1).filter((point) => point.machine === measured.machine).slice(0, TREND_WINDOW);
  const median = before.length === 0 ? null : medianOf(before.map((point) => point.seconds));
  const budget = measured.budgetSeconds ?? null;
  const figure = measured.budgetMeasure === "cpu" ? (measured.cpuSeconds ?? null) : measured.seconds;
  if (budget !== null && figure !== null) {
    return { ...base, median, growing: figure > budget, budgetSeconds: budget, rule: "budget" };
  }
  const growing =
    median !== null &&
    before.length >= TREND_MIN_HISTORY &&
    measured.seconds * 100 > median * TREND_RATIO_PERCENT &&
    measured.seconds - median >= TREND_MIN_DELTA_SECONDS;
  return { ...base, median, growing, budgetSeconds: budget, rule: "median" };
}

function medianOf(values: number[]): number {
  const sorted = [...values].sort((a, b) => a - b);
  const middle = Math.floor(sorted.length / 2);
  return sorted.length % 2 === 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
}
