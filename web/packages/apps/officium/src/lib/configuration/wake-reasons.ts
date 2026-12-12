import type { WriteResult } from "../backlog/types";
import { memoryWakeReasons, memorySetWakeReasons } from "./memory-wake-reasons";
import { MEMORY_BACKEND, projectRequest, projectWrite } from "./project-api";

/**
 * `GET`/`PUT /projects/{id}/wake-reasons` (JAVA-1831): the ordered closed list of reasons an agent's human card must
 * name. An empty list means the check is off. `openCards` counts the open human cards naming each reason, and
 * `unnamed` holds the keys of the ones that name none.
 */
export interface WakeReason {
  id: string;
  name: string;
  hint: string | null;
  openCards: number;
}

export interface WakeReasonSettings {
  reasons: WakeReason[];
  unnamed: string[];
  version: number;
  updatedAt: string | null;
}

export type WakeReasonDraft = Pick<WakeReason, "id" | "name" | "hint">;

export async function getWakeReasons(projectId: string): Promise<WakeReasonSettings> {
  if (MEMORY_BACKEND) return memoryWakeReasons(projectId);
  return projectRequest<WakeReasonSettings>(`/projects/${projectId}/wake-reasons`, { cache: "no-store" });
}

export async function setWakeReasons(
  projectId: string,
  input: { expectedVersion: number; reasons: WakeReasonDraft[] },
): Promise<WriteResult<WakeReasonSettings>> {
  if (MEMORY_BACKEND) return memorySetWakeReasons(projectId, input);
  return projectWrite<WakeReasonSettings>(`/projects/${projectId}/wake-reasons`, { method: "PUT", body: JSON.stringify(input) });
}
