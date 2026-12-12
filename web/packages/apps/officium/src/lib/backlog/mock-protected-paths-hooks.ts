import { memoryProtectedPaths, memoryProtectedPathsWrittenElsewhere } from "../configuration/memory-protected-paths";

/** The protected-paths setting, played by a spec (card://JAVA-2159), apart so `mock-test-hooks.ts` stays under its bar. */
export interface ProtectedPathsMockHooks {
  /** Another owner saves the perimeter over the stored one: the version moves, so this tab's next save is stale. */
  simulateProtectedPathsWrite: typeof memoryProtectedPathsWrittenElsewhere;
  /** The perimeter, version and time the twin holds for the project. */
  protectedPathsOf: typeof memoryProtectedPaths;
}

export const protectedPathsMockHooks = (): ProtectedPathsMockHooks => ({
  simulateProtectedPathsWrite: memoryProtectedPathsWrittenElsewhere,
  protectedPathsOf: memoryProtectedPaths,
});
