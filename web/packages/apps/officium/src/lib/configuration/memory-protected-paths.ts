// The tab's twin of `ProtectedPathsSettings` (JAVA-2159), for the memory build (the demo and the e2e suite): one setting
// per project, versioned from 0, a missing row meaning off, written in the server's order: owner, version, validity.
import { ApiError } from "../backlog/api-error";
import { getSharedBacklogRepository } from "../backlog/memory-repository";
import type { WriteResult } from "../backlog/types";
import { MAX_PROTECTED_ENTRIES, MAX_PROTECTED_TEXT, type ProtectedPathDraft, type ProtectedPathsSettings } from "./protected-paths";

const OFF: ProtectedPathsSettings = { enabled: false, entries: [], version: 0, updatedAt: null };
const settings = new Map<string, ProtectedPathsSettings>();

export const memoryProtectedPaths = (projectId: string): ProtectedPathsSettings => settings.get(projectId) ?? OFF;

function validate(entries: ProtectedPathDraft[]) {
  if (entries.length > MAX_PROTECTED_ENTRIES) {
    throw new ApiError("protected_paths_invalid", `At most ${MAX_PROTECTED_ENTRIES} entries`, 422, { field: "entries" });
  }
  entries.forEach((e, i) => {
    const bad = (field: string, message: string) => new ApiError("protected_paths_invalid", message, 422, { field: `entries[${i}].${field}` });
    if (!e.glob.trim() || e.glob.length > MAX_PROTECTED_TEXT) throw bad("glob", "A glob is 1 to 200 characters");
    if (!e.reason.trim() || e.reason.length > MAX_PROTECTED_TEXT) throw bad("reason", "A reason is 1 to 200 characters");
  });
}

function store(projectId: string, enabled: boolean, entries: ProtectedPathDraft[]): ProtectedPathsSettings {
  const next = {
    enabled,
    entries: entries.map((e) => ({ glob: e.glob.trim(), reason: e.reason.trim() })),
    version: memoryProtectedPaths(projectId).version + 1,
    updatedAt: new Date().toISOString(),
  };
  settings.set(projectId, next);
  return next;
}

export async function memorySetProtectedPaths(
  projectId: string,
  input: { expectedVersion: number; enabled: boolean; entries: ProtectedPathDraft[] },
): Promise<WriteResult<ProtectedPathsSettings>> {
  const project = await getSharedBacklogRepository().getProject(projectId);
  if (project?.role !== "owner") throw new ApiError("forbidden", "Only a project owner can change the protected paths", 403);
  const current = memoryProtectedPaths(projectId);
  if (current.version !== input.expectedVersion) {
    return { error: "version_conflict", message: "The protected paths changed since you last read them", current };
  }
  validate(input.entries);
  return store(projectId, input.enabled, input.entries);
}

/** The test hook's lever: another owner saving the perimeter, so the next save of this tab is stale. */
export function memoryProtectedPathsWrittenElsewhere(projectId: string, enabled: boolean, entries: ProtectedPathDraft[]): ProtectedPathsSettings {
  return store(projectId, enabled, entries);
}
