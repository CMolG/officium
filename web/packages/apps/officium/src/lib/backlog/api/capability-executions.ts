import type { CapabilityExecution } from "../capability-execution-types";
import { ApiWakeReasons } from "./wake-reasons";

/** `GET /projects/{id}/executions` and `/cards/{key}/executions` (JAVA-1839). */
export class ApiCapabilityExecutions extends ApiWakeReasons {
  async listCapabilityExecutions(projectId: string, query: { card?: string; limit?: number } = {}): Promise<CapabilityExecution[]> {
    const qs = query.limit ? `?limit=${query.limit}` : "";
    const path = query.card ? `/cards/${encodeURIComponent(query.card)}/executions` : "/executions";
    return this.request<CapabilityExecution[]>(`/projects/${projectId}${path}${qs}`);
  }
}
