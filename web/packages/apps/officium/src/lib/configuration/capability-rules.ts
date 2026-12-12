import type { WriteResult } from "../backlog/types";
import { MEMORY_BACKEND, projectRequest, projectWrite } from "./project-api";

export interface CapabilityRule {
  name: string;
  phase: string;
  category: string | null;
  signal: string | null;
  capability: string;
}
export interface CapabilityRuleSettings {
  rules: CapabilityRule[];
  version: number;
  updatedAt: string | null;
}
const memory = new Map<string, CapabilityRuleSettings>();
export async function getCapabilityRules(
  projectId: string,
): Promise<CapabilityRuleSettings> {
  if (MEMORY_BACKEND)
    return memory.get(projectId) ?? { rules: [], version: 0, updatedAt: null };
  return projectRequest(`/projects/${projectId}/capability-rules`, {
    signal: AbortSignal.timeout(15000),
  });
}
export async function setCapabilityRules(
  projectId: string,
  input: { expectedVersion: number; rules: CapabilityRule[] },
): Promise<WriteResult<CapabilityRuleSettings>> {
  if (MEMORY_BACKEND) {
    const current = memory.get(projectId) ?? {
      rules: [],
      version: 0,
      updatedAt: null,
    };
    if (current.version !== input.expectedVersion)
      return {
        error: "version_conflict",
        message: "Reload the saved rules.",
        current,
      };
    const saved = {
      rules: structuredClone(input.rules),
      version: current.version + 1,
      updatedAt: new Date().toISOString(),
    };
    memory.set(projectId, saved);
    return saved;
  }
  return projectWrite(`/projects/${projectId}/capability-rules`, {
    method: "PUT",
    body: JSON.stringify(input),
    signal: AbortSignal.timeout(15000),
  });
}
