import { apiFetch } from "@javadaba/sdk/platform";

import { USES_MEMORY_BACKEND } from "../backlog/get-repository";
import { memoryListing, memoryRun } from "./sweep-requests-memory";

/**
 * The Run sweep button's side of the API (card://JAVA-1615): who could run a sweep, the latest request of each
 * branch, and the ask itself. A refusal keeps its words: the server's message carries the command to run by hand.
 */

/** Who runs a sweep: the project's autoloop or an agent window. */
export type Runner = "loop" | "window";

export type SweepRequest = {
  id: string;
  branch: string;
  state: "queued" | "running" | "done" | "failed";
  failureReason: string | null;
  /** Who took the request; null while it waits (the server's lowercase runner kind). */
  runnerKind?: Runner | null;
};
export type Availability = { loopBranches: string[]; windows: number; command: string };
export type Listing = { requests: SweepRequest[]; availability: Availability };
export type RunResult = { ok: true; request: SweepRequest } | { ok: false; error: string; message: string };

/** How the first read of the listing went: until it answers the button knows nothing, and never invents who is online. */
export type ListStatus = "loading" | "ready" | "error";

export type ButtonState =
  | { kind: "idle" | "done" | "viewer" | "loading" | "error" }
  | { kind: "queued" | "running"; runner: Runner | null }
  | { kind: "failed"; reason: string | null }
  | { kind: "disabled"; command: string };

export const NOBODY: Listing = { requests: [], availability: { loopBranches: [], windows: 0, command: "" } };

/** True while a request of the branch waits or runs: the page polls, and a second click queues nothing. */
export function isPending(request: SweepRequest | undefined): boolean {
  return request?.state === "queued" || request?.state === "running";
}

/** Who runs a pending request: the one that took it, else the one that will (a loop on the branch wins over a window). */
function runnerOf(request: SweepRequest, availability: Availability, branch: string): Runner | null {
  if (request.runnerKind) return request.runnerKind;
  if (request.state === "running") return null;
  if (availability.loopBranches.includes(branch)) return "loop";
  return availability.windows > 0 ? "window" : null;
}

/**
 * What the branch's button shows, from its latest request, who is online and whether the person can edit. The server's
 * command is bare: the branch is appended here, once. Before the first read answers (or when it failed) nothing is known,
 * so the button says that instead of "nobody online".
 */
export function sweepButtonState(request: SweepRequest | undefined, availability: Availability, branch: string, canEdit = true, status: ListStatus = "ready"): ButtonState {
  if (status !== "ready") return { kind: status };
  if (request && isPending(request)) return { kind: request.state as "queued" | "running", runner: runnerOf(request, availability, branch) };
  if (!canEdit) return { kind: "viewer" };
  if (request?.state === "failed") return { kind: "failed", reason: request.failureReason };
  const online = availability.windows > 0 || availability.loopBranches.includes(branch);
  if (!online) return { kind: "disabled", command: `${availability.command} --branch ${branch}`.trim() };
  return { kind: request?.state === "done" ? "done" : "idle" };
}

export async function loadSweepRequests(projectId: string): Promise<Listing> {
  if (USES_MEMORY_BACKEND) return memoryListing();
  const res = await apiFetch(`/api/officium/v1/projects/${projectId}/systema/sweep-requests`);
  if (!res.ok) throw new Error(`Systema answered ${res.status}`);
  return (await res.json()) as Listing;
}

export async function requestSweep(projectId: string, branch: string): Promise<RunResult> {
  if (USES_MEMORY_BACKEND) return memoryRun(branch);
  try {
    const res = await apiFetch(`/api/officium/v1/projects/${projectId}/systema/branches:runSweep`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ branch }),
    });
    if (res.ok) return await acceptedRequest(res);
    const body = (await res.json().catch(() => ({}))) as { error?: string; message?: string };
    return { ok: false, error: body.error ?? `status_${res.status}`, message: body.message ?? "" };
  } catch {
    return { ok: false, error: "network", message: "" };
  }
}

/** A 202 whose body is not a request is a refusal the button can show, never a rejection. */
async function acceptedRequest(res: Response): Promise<RunResult> {
  const body = (await res.json().catch(() => null)) as Partial<SweepRequest> | null;
  if (typeof body?.id !== "string" || typeof body.state !== "string") return { ok: false, error: "bad_response", message: "" };
  return { ok: true, request: body as SweepRequest };
}
