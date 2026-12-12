import type { ControlBranch } from "./control-branches";

/** The in-memory backend is the web build's: Android always talks to the API. */
export function memoryAnswer(): ControlBranch[] {
  return [];
}
