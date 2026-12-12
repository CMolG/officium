import type { CapabilityExecution } from "./capability-execution-types";

export interface CapabilityExecutionRepository {
  /** The project's capability executions, newest first; `card` narrows it to one card. Agents report them, the web never does. */
  listCapabilityExecutions(projectId: string, query?: { card?: string; limit?: number }): Promise<CapabilityExecution[]>;
}
