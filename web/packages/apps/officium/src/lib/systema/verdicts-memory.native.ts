import type { HistoryEntry, Sweep } from "./verdicts";

/** The in-memory backend is the web build's: Android always talks to the API. */
export function memorySweeps(): Record<string, Sweep> {
  return {};
}

export function memoryHistory(): HistoryEntry[] | "error" {
  return [];
}
