import type { Priority, Status, WriteResult } from "../backlog/types";
import { memoryApplyBackfill, memoryPreviewBackfill } from "./memory-precedence";
import { MEMORY_BACKEND, projectRequest, projectWrite } from "./project-api";

/** `GET`/`POST /projects/{id}/precedence/{ruleId}/backfill` (JAVA-1691): the open cards a `join` rule would bring into the active sprint. */
export interface BackfillCard {
  key: string;
  title: string;
  status: Status;
  priority: Priority;
  /** The name of the sprint the card sits in now, or null for the backlog. */
  sprint: string | null;
}

export interface BackfillPreview {
  ruleId: string;
  ruleName: string;
  version: number;
  sprint: { id: string; name: string };
  count: number;
  cards: BackfillCard[];
}

export interface BackfillApplied {
  ruleId: string;
  ruleName: string;
  version: number;
  sprint: { id: string; name: string };
  moved: string[];
}

const path = (projectId: string, ruleId: string) => `/projects/${projectId}/precedence/${ruleId}/backfill`;

export async function previewBackfill(projectId: string, ruleId: string): Promise<BackfillPreview> {
  if (MEMORY_BACKEND) return memoryPreviewBackfill(projectId, ruleId);
  return projectRequest<BackfillPreview>(path(projectId, ruleId));
}

/**
 * Applies the preview under the list's version. The server's `409 version_conflict` is a `WriteResult` (its `current` is
 * not read: the page reloads the preview); `409 precedence_no_active_sprint` stays an `ApiError`, told apart by its code.
 */
export async function applyBackfill(projectId: string, ruleId: string, expectedVersion: number): Promise<WriteResult<BackfillApplied>> {
  if (MEMORY_BACKEND) return memoryApplyBackfill(projectId, ruleId, expectedVersion);
  return projectWrite<BackfillApplied>(path(projectId, ruleId), { method: "POST", body: JSON.stringify({ expectedVersion }) });
}
