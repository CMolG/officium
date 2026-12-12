import { beatAutoloop, reportAutoloopFault, setAutoloopGate } from "../autoloop/memory-autoloop";
import { gateMockHooks, type GateMockHooks } from "./mock-gate-hooks";
import { glossaryMockHooks, type GlossaryMockHooks } from "./mock-glossary-hooks";
import { protectedPathsMockHooks, type ProtectedPathsMockHooks } from "./mock-protected-paths-hooks";
import { telemetryMockHooks, type TelemetryMockHooks } from "./mock-telemetry-hooks";
import { wakeReasonsMockHooks, type WakeReasonsMockHooks } from "./mock-wake-reasons-hooks";
import { precedenceRulesMockHooks, type PrecedenceRulesMockHooks } from "./mock-precedence-rules-hooks";

/** The autoloop's supervisor, played by a spec (card://JAVA-1528), apart so `mock-test-hooks.ts` stays under its bar. */
export interface AutoloopMockHooks extends GateMockHooks, PrecedenceRulesMockHooks, WakeReasonsMockHooks, GlossaryMockHooks,
  ProtectedPathsMockHooks, TelemetryMockHooks {
  /** Mirrors `autoloop.heartbeat`: a loop beats `running` or `idle` (`at` in ms backdates it); answers its order. */
  beatAutoloop: typeof beatAutoloop;
  /** Opens the integration gate (card://JAVA-1820) with the given fields over an empty one; null closes it. */
  setAutoloopGate: typeof setAutoloopGate;
  /** The machine watcher's report (card://JAVA-2233); phase `recovered` clears it. */
  reportAutoloopFault: typeof reportAutoloopFault;
}

export const autoloopMockHooks = (): AutoloopMockHooks => ({
  beatAutoloop,
  setAutoloopGate,
  reportAutoloopFault,
  ...gateMockHooks(),
  ...precedenceRulesMockHooks(),
  ...wakeReasonsMockHooks(),
  ...protectedPathsMockHooks(),
  ...telemetryMockHooks(),
  ...glossaryMockHooks(),
});
