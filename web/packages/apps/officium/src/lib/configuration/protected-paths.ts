import type { WriteResult } from "../backlog/types";
import { memoryProtectedPaths, memorySetProtectedPaths } from "./memory-protected-paths";
import { MEMORY_BACKEND, projectRequest, projectWrite } from "./project-api";

/**
 * `GET`/`PUT /projects/{id}/protected-paths` (JAVA-2159): the perimeter a card's change may not cross without a
 * person's answer. A missing row means off. `regex` is what the server compiled from the glob; the tab never reads it.
 */
export interface ProtectedPathEntry {
  glob: string;
  reason: string;
  regex?: string;
}

export interface ProtectedPathsSettings {
  enabled: boolean;
  entries: ProtectedPathEntry[];
  version: number;
  updatedAt: string | null;
}

export type ProtectedPathDraft = Pick<ProtectedPathEntry, "glob" | "reason">;

export const MAX_PROTECTED_ENTRIES = 50;
export const MAX_PROTECTED_TEXT = 200;

export type ProtectedPathsAnswer = "allow" | "sendBack";

/** The path and init of `POST /projects/{id}/cards/{card}/protected-paths/answer`: a person's answer on a hold. */
export function protectedPathsAnswerCall(projectId: string, cardKey: string, answer: ProtectedPathsAnswer, note?: string): [string, RequestInit] {
  const trimmed = note?.trim();
  return [
    `/projects/${projectId}/cards/${cardKey}/protected-paths/answer`,
    { method: "POST", body: JSON.stringify({ answer, ...(trimmed ? { note: trimmed } : {}) }) },
  ];
}

export async function getProtectedPaths(projectId: string): Promise<ProtectedPathsSettings> {
  if (MEMORY_BACKEND) return memoryProtectedPaths(projectId);
  return projectRequest<ProtectedPathsSettings>(`/projects/${projectId}/protected-paths`);
}

export async function setProtectedPaths(
  projectId: string,
  input: { expectedVersion: number; enabled: boolean; entries: ProtectedPathDraft[] },
): Promise<WriteResult<ProtectedPathsSettings>> {
  if (MEMORY_BACKEND) return memorySetProtectedPaths(projectId, input);
  return projectWrite<ProtectedPathsSettings>(`/projects/${projectId}/protected-paths`, { method: "PUT", body: JSON.stringify(input) });
}
