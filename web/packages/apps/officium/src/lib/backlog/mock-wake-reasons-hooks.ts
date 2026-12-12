import { memoryWakeReasonInUse, memoryWakeReasons, memoryWakeReasonsWrittenElsewhere } from "../configuration/memory-wake-reasons";

/** The wake-reason list, played by a spec (card://JAVA-1831), apart so `mock-test-hooks.ts` stays under its bar. */
export interface WakeReasonsMockHooks {
  /** Another owner saves this list over the stored one: the version moves, so this tab's next save is stale. */
  simulateWakeReasonsWrite: typeof memoryWakeReasonsWrittenElsewhere;
  /** Marks open human cards as naming a reason, so removing that reason is refused. */
  simulateWakeReasonInUse: typeof memoryWakeReasonInUse;
  /** The list, version and time the twin holds for the project. */
  wakeReasonsOf: typeof memoryWakeReasons;
}

export const wakeReasonsMockHooks = (): WakeReasonsMockHooks => ({
  simulateWakeReasonsWrite: memoryWakeReasonsWrittenElsewhere,
  simulateWakeReasonInUse: memoryWakeReasonInUse,
  wakeReasonsOf: memoryWakeReasons,
});
