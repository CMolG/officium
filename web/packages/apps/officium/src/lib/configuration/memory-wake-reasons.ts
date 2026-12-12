// The tab's twin of `WakeReasonSettings` (JAVA-1831), for the memory build (the demo and the e2e suite): one list per
// project, versioned from 0, written in the server's order: owner check, version, then the list's validity.
import { ApiError } from "../backlog/api-error";
import { getSharedBacklogRepository } from "../backlog/memory-repository";
import type { WriteResult } from "../backlog/types";
import { memoryWakeReasons, wakeReasonLists as lists } from "./wake-reason-names";
import type { WakeReasonDraft, WakeReasonSettings } from "./wake-reasons";

export { memoryWakeReasons };

/** Open human cards naming a reason, per project and reason id: what a spec plays with `memoryWakeReasonInUse`. */
const inUse = new Map<string, Record<string, number>>();

const counted = (projectId: string, reasons: WakeReasonDraft[]) =>
  reasons.map((r) => ({ ...r, hint: r.hint?.trim() || null, openCards: inUse.get(projectId)?.[r.id] ?? 0 }));

function validate(reasons: WakeReasonDraft[]) {
  const ids = new Set<string>();
  const names = new Set<string>();
  reasons.forEach((r, i) => {
    const bad = (field: string, message: string) => new ApiError("wake_reasons_invalid", message, 422, { field: `reasons[${i}].${field}` });
    if (!/^[a-z][a-z0-9-]{0,39}$/.test(r.id)) throw bad("id", "An id is lowercase letters, digits and hyphens");
    if (!r.name.trim()) throw bad("name", "A reason needs a name");
    if (ids.has(r.id)) throw bad("id", "Two reasons share an id");
    if (names.has(r.name.trim().toLowerCase())) throw bad("name", "Two reasons share a name");
    ids.add(r.id);
    names.add(r.name.trim().toLowerCase());
  });
  if (reasons.length > 20) throw new ApiError("wake_reasons_invalid", "At most 20 reasons", 422, { field: "reasons" });
}

function store(projectId: string, reasons: WakeReasonDraft[]): WakeReasonSettings {
  const next = { reasons: counted(projectId, reasons), unnamed: [], version: memoryWakeReasons(projectId).version + 1, updatedAt: new Date().toISOString() };
  lists.set(projectId, next);
  getSharedBacklogRepository().notifyWakeReasonsChanged(projectId, next.version);
  return next;
}

export async function memorySetWakeReasons(
  projectId: string,
  input: { expectedVersion: number; reasons: WakeReasonDraft[] },
): Promise<WriteResult<WakeReasonSettings>> {
  const project = await getSharedBacklogRepository().getProject(projectId);
  if (project?.role !== "owner") throw new ApiError("forbidden", "Only a project owner can change the wake reasons", 403);
  const current = memoryWakeReasons(projectId);
  if (current.version !== input.expectedVersion) {
    return { error: "version_conflict", message: "The wake reasons changed since you last read them", current };
  }
  validate(input.reasons);
  const used = current.reasons.find((r) => r.openCards > 0 && !input.reasons.some((n) => n.id === r.id));
  if (used) throw new ApiError("wake_reason_in_use", `Wake reason ${used.id} is named by open human cards; move them to another reason first.`, 409);
  return store(projectId, input.reasons);
}

/** The test hook's lever: another owner saving a list, so the next save of this tab is stale. */
export function memoryWakeReasonsWrittenElsewhere(projectId: string, reasons: WakeReasonDraft[]): WakeReasonSettings {
  return store(projectId, reasons);
}

/** The test hook's lever: open human cards naming a reason, so removing it is refused. */
export function memoryWakeReasonInUse(projectId: string, reasonId: string, openCards: number): WakeReasonSettings {
  inUse.set(projectId, { ...inUse.get(projectId), [reasonId]: openCards });
  const current = memoryWakeReasons(projectId);
  const next = { ...current, reasons: counted(projectId, current.reasons) };
  lists.set(projectId, next);
  return next;
}
