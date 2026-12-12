import { usesMemoryBackend } from "../backlog/backend-scope";
import type { WriteResult } from "../backlog/types";
import { projectRequest, projectWrite } from "./project-api";

/**
 * Configuration, Sharing (Off-Shell 9.03, owner decision): what a project shows the people it shares its board with.
 * The one setting so far is whether VIEWERS see who did the work (an AI agent or a person, the assignees, who made the
 * last change). `GET`/`PUT /projects/{id}/sharing` (JAVA-1929): readable by every member, written by the owner under
 * `expectedVersion`. A project that never set it shows names (`showWho` true, version 0); when it is off the server
 * itself leaves the names out of what a viewer reads.
 */
export interface SharingSettings {
  showWho: boolean;
  version: number;
}

/** The in-memory build keeps the setting per project, so the whole flow is testable without a server. */
const memory = new Map<string, SharingSettings>();

export async function getSharing(projectId: string): Promise<SharingSettings> {
  if (usesMemoryBackend()) return memory.get(projectId) ?? { showWho: true, version: 0 };
  return projectRequest<SharingSettings>(`/projects/${projectId}/sharing`);
}

export async function setSharing(projectId: string, input: { showWho: boolean; expectedVersion: number }): Promise<WriteResult<SharingSettings>> {
  if (usesMemoryBackend()) {
    const next = { showWho: input.showWho, version: input.expectedVersion + 1 };
    memory.set(projectId, next);
    return next;
  }
  return projectWrite<SharingSettings>(`/projects/${projectId}/sharing`, { method: "PUT", body: JSON.stringify(input) });
}
