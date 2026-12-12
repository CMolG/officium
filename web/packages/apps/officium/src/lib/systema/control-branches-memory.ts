import type { ControlBranch } from "./control-branches";

/** What the in-memory backend answers until a spec sets its own through `window.__OFFICIUM_SYSTEMA__`. */
const DEMO: ControlBranch[] = [
  {
    name: "control/sprint-5",
    baseRef: "origin/main",
    status: "OPEN",
    openedAt: "2026-11-10T09:00:00Z",
    baseline: { state: "completed", finishedAt: "2026-11-10T09:04:00Z", domains: [{ domain: "tests", score: 87 }], snapshotId: "snap-sprint-5" },
  },
  {
    name: "control/hotfix-login",
    baseRef: "origin/main",
    status: "OPEN",
    openedAt: "2026-11-12T15:30:00Z",
    baseline: { state: "completed", finishedAt: "2026-11-12T15:31:00Z", domains: [], snapshotId: "snap-hotfix" },
  },
  {
    name: "control/sprint-4",
    baseRef: "origin/main",
    status: "MERGED",
    openedAt: "2026-10-20T09:00:00Z",
    baseline: { state: "completed", finishedAt: "2026-10-20T09:03:00Z", domains: [{ domain: "tests", score: 79 }], snapshotId: "snap-sprint-4" },
  },
];

declare global {
  interface Window {
    __OFFICIUM_SYSTEMA__?: { answer: ControlBranch[] | "error" };
  }
}

/** The in-memory backend's answer: the demo, or what a spec set; the failure throws as the API client would. */
export function memoryAnswer(): ControlBranch[] {
  const answer = window.__OFFICIUM_SYSTEMA__?.answer ?? DEMO;
  if (answer === "error") throw new Error("Systema answered 500");
  return answer;
}
