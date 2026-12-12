import type { SystemGraph } from "./graph-artifact";

/** The in-memory backend is the web build's: Android always talks to the API. */
export function memoryGraph(_snapshotId: string): SystemGraph | null {
  return null;
}
