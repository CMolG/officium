import type { Actor } from "./types";

/** How one suite did in a test run (officium-api.md §8.12, JAVA-766). */
export interface TestSuiteResult {
  name: string;
  ok: boolean;
  seconds: number;
  /** The project's own word for the kind of suite (`fast`, `integration`); optional (JAVA-2351). */
  tier?: string;
  /** The suite's allowance. With one, `growing` means the measured run is over it. */
  budgetSeconds?: number;
  /** What the budget is measured in: `wall` (default) or `cpu` (judged by `cpuSeconds`). */
  budgetMeasure?: "wall" | "cpu";
  cpuSeconds?: number;
  /** Not run: its content was already proven. Passing, 0 s, and never a gap in the history. */
  carried?: boolean;
}

/** One full test run, as the project's runner posted it with the pipeline token. */
export interface TestRun {
  id: string;
  /** The commit it ran on. */
  ref: string;
  branch: string;
  machine: string;
  startedAt: string;
  finishedAt: string | null;
  failed: number;
  totalSeconds: number;
  suites: TestSuiteResult[];
  recordedBy: Actor;
  recordedAt: string;
}

export interface SuiteTrendPoint {
  ref: string;
  startedAt: string;
  ok: boolean;
  seconds: number;
  machine?: string;
  tier?: string;
  budgetSeconds?: number;
  budgetMeasure?: "wall" | "cpu";
  cpuSeconds?: number;
  carried?: boolean;
}

/**
 * A suite over its last runs. `median` is of the passing runs before the latest passing one;
 * `growing` when that one is over 125% of it and 10 s above, with 5 runs to compare (§8.12).
 */
export interface SuiteTrend {
  suite: string;
  /** The newest run, passing or not; null only for a suite with no points. */
  latest: SuiteTrendPoint | null;
  median: number | null;
  growing: boolean;
  tier?: string | null;
  budgetSeconds?: number | null;
  /** `budget` when the measured run carries a budget, else `median`. */
  rule?: "budget" | "median";
  /** The suite's oldest passing, not carried point ever recorded. */
  first?: SuiteTrendPoint | null;
  /** Newest first. */
  points: SuiteTrendPoint[];
}
