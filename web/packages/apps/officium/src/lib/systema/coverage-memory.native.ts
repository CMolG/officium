import type { CoverageReport } from "./coverage-report";

/** The in-memory backend is the web build's: Android always talks to the API. */
export function memoryCoverage(_snapshotId: string): CoverageReport | null {
  return null;
}
