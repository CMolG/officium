import type { HistoryEntry, Sweep } from "./verdicts";

/** What the in-memory backend answers until a spec sets its own through `window.__OFFICIUM_SWEEPS__` / `__OFFICIUM_HISTORY__`. */
const DEMO_SWEEPS: Record<string, Sweep> = {
  "control/sprint-5": {
    sweepId: "snap-sprint-5-tip",
    sweepBaseRef: "b7d41c09e2aa",
    openedBaseRef: "a1c0ffee1234",
    baseMoved: true,
    gate: { verdict: "FAILED", conditions: [{ name: "coverage-drop", measured: true, passed: false, detail: "packages/apps/officium: line 80% to 70% (10 points)" }, { name: "mutation-score", measured: true, passed: false, detail: "packages/apps/officium scores 62.0 (below 70.0, 2 new survivors)" }, { name: "no-new-ratchet-debt", measured: true, passed: true, detail: "No new ratchet debt" }, { name: "no-red-suite", measured: true, passed: true, detail: "No red suite" }] },
    domains: [
      {
        domain: "tests",
        verdict: "REGRESSED",
        baselineScore: 87,
        sweepScore: 50,
        newFindings: [{ id: "tests:red:api", title: "Suite api is red", path: null, evidence: "commit 3fa9c1d20b7e, attestation run 2026-11-20T04:00Z" }],
      },
    ],
  },
  "control/hotfix-login": { sweepId: "snap-hotfix-tip", sweepBaseRef: "a1c0ffee1234", openedBaseRef: "a1c0ffee1234", baseMoved: false, domains: [{ domain: "tests", verdict: "NOT_MEASURED", baselineScore: null, sweepScore: null, newFindings: [] }] },
};

const DEMO_HISTORY: HistoryEntry[] = [
  { name: "control/sprint-4", mergeCommit: "9f2c1d7a0b3e", mergedAt: "2026-11-03T10:00:00Z", sweepId: "snap-sprint-4", scores: [{ domain: "tests", score: 79 }] },
  { name: "control/sprint-3", mergeCommit: "5b1e8c2d4f60", mergedAt: "2026-10-20T10:00:00Z", sweepId: "snap-sprint-3", scores: [{ domain: "tests", score: 72 }] },
  { name: "control/sprint-2", mergeCommit: "c77a0e9b1d23", mergedAt: "2026-10-06T10:00:00Z", sweepId: "snap-sprint-2", scores: [{ domain: "tests", score: 68 }] },
];

export function memorySweeps(): Record<string, Sweep> {
  return window.__OFFICIUM_SWEEPS__ ?? DEMO_SWEEPS;
}

export function memoryHistory(): HistoryEntry[] | "error" {
  return window.__OFFICIUM_HISTORY__ ?? DEMO_HISTORY;
}

declare global {
  interface Window {
    __OFFICIUM_SWEEPS__?: Record<string, Sweep>;
    __OFFICIUM_HISTORY__?: HistoryEntry[] | "error";
  }
}
