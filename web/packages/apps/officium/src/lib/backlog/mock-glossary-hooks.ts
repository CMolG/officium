import { memoryGlossary, memoryGlossaryWrittenElsewhere } from "../configuration/memory-glossary";

/** The term store, played by a spec (card://JAVA-1830), apart so `mock-test-hooks.ts` stays under its bar. */
export interface GlossaryMockHooks {
  /** Another owner saves these terms over the stored ones, so this tab's next save of an older version is stale. */
  simulateGlossaryWrite: typeof memoryGlossaryWrittenElsewhere;
  /** The terms and the checker switch the twin holds for the project. */
  glossaryOf: typeof memoryGlossary;
}

export const glossaryMockHooks = (): GlossaryMockHooks => ({ simulateGlossaryWrite: memoryGlossaryWrittenElsewhere, glossaryOf: memoryGlossary });
