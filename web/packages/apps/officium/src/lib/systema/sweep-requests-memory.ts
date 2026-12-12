import type { Listing, RunResult } from "./sweep-requests";

declare global {
  interface Window {
    /**
     * What a spec sets: the listing every poll answers, and what a click answers (default: queued). An accepted click
     * joins the listing like the server would, and `asked` counts the branches a spec's clicks sent. `listFails` makes
     * every read fail and `listHolds` makes it hang, so a spec can show the error and the loading states.
     */
    __OFFICIUM_SWEEP_REQUESTS__?: { listing: Listing; run?: RunResult; asked?: string[]; listFails?: boolean; listHolds?: boolean };
  }
}

const DEMO: Listing = { requests: [], availability: { loopBranches: ["control/sprint-5"], windows: 0, command: "node .harness/skills/systema/scripts/systema.mjs sweep" } };

export function memoryListing(): Promise<Listing> {
  const state = window.__OFFICIUM_SWEEP_REQUESTS__;
  if (state?.listHolds) return new Promise(() => undefined);
  if (state?.listFails) return Promise.reject(new Error("memory listing fails"));
  return Promise.resolve(state?.listing ?? DEMO);
}

export function memoryRun(branch: string): RunResult {
  const state = window.__OFFICIUM_SWEEP_REQUESTS__;
  const result: RunResult = state?.run ?? { ok: true, request: { id: "memory-request", branch, state: "queued", failureReason: null } };
  if (!state) return result;
  state.asked = [...(state.asked ?? []), branch];
  if (result.ok) state.listing = { ...state.listing, requests: [...state.listing.requests.filter((r) => r.branch !== branch), result.request] };
  return result;
}
