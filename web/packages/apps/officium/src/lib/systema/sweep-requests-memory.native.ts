import { NOBODY, type Listing, type RunResult } from "./sweep-requests";

/** The in-memory backend is the web build's: Android always talks to the API. */
export function memoryListing(): Listing {
  return NOBODY;
}

export function memoryRun(): RunResult {
  return { ok: false, error: "memory_backend", message: "" };
}
