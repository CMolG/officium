import type { CapabilityExecution } from "../capability-execution-types";
import { MemoryWakeReasons } from "./wake-reasons";

const SEED: CapabilityExecution = {
  id: "00000000-0000-4000-8000-000000001839",
  card: "OFF-101",
  capability: "code-review-ultra",
  version: 1,
  approach: "cloud",
  phase: "review",
  role: "code-reviewer",
  ranBy: { kind: "agent", accountId: "agent-1", name: "Claude Code", agentName: "Claude Code", machine: "demo-loop-1" },
  artifactUrl: "https://claude.ai/code/demo-review",
  canOpen: { accountId: "you", name: "You" },
  status: "succeeded",
  cost: 1.4,
  costUnit: "usd",
  durationMs: 312000,
  createdAt: "2026-11-20T10:00:00.000Z",
};

/** The capability executions of the demo (JAVA-1839): one seeded run, read-only like the real surface. */
export class MemoryCapabilityExecutions extends MemoryWakeReasons {
  private readonly executions = new Map<string, CapabilityExecution[]>();

  protected seedCapabilityExecutions(projectId: string) {
    this.executions.set(projectId, [SEED]);
  }

  async listCapabilityExecutions(projectId: string, query: { card?: string; limit?: number } = {}): Promise<CapabilityExecution[]> {
    this.count("listCapabilityExecutions");
    this.requireRecord(projectId);
    return (this.executions.get(projectId) ?? [])
      .filter((e) => !query.card || e.card === query.card)
      .slice(0, query.limit ?? 50)
      .map((e) => ({ ...e }));
  }
}
