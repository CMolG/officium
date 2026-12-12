import { memoryTelemetry, memoryTelemetryCollector } from "../configuration/memory-telemetry";

/** The trace export setting, played by a spec (card://JAVA-2160), apart so `mock-test-hooks.ts` stays under its bar. */
export interface TelemetryMockHooks {
  /** The pretend collector answers `{status, error}` (null: healthy again); the last delivery reads accordingly. */
  simulateTelemetryCollector: typeof memoryTelemetryCollector;
  /** The setting the twin holds for the project. */
  telemetryOf: typeof memoryTelemetry;
}

export const telemetryMockHooks = (): TelemetryMockHooks => ({
  simulateTelemetryCollector: memoryTelemetryCollector,
  telemetryOf: memoryTelemetry,
});
