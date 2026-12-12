// The tab's twin of the trace export setting (JAVA-2160), for the memory build (the demo and the e2e suite): one row per
// project, a missing row meaning off, owner only, header values kept out of every answer, as the server does.
import { ApiError } from "../backlog/api-error";
import { getSharedBacklogRepository } from "../backlog/memory-repository";
import type { TelemetryInput, TelemetrySettings, TelemetryTestResult } from "./telemetry";

const OFF: TelemetrySettings = { enabled: false, endpoint: null, headerNames: [], exportedUntil: null, lastAttemptAt: null, lastStatus: null, lastError: null };
const rows = new Map<string, TelemetrySettings>();
/** What the pretend collector answers: 200 until a spec makes it fail. */
const collectors = new Map<string, TelemetryTestResult>();

export const memoryTelemetry = (projectId: string): TelemetrySettings => rows.get(projectId) ?? OFF;

async function requireOwner(projectId: string) {
  const project = await getSharedBacklogRepository().getProject(projectId);
  if (project?.role !== "owner") throw new ApiError("forbidden", "Only a project owner can change the trace export", 403);
}

export async function memorySetTelemetry(projectId: string, input: TelemetryInput): Promise<TelemetrySettings> {
  await requireOwner(projectId);
  const endpoint = input.endpoint.trim();
  if (!endpoint.startsWith("https://")) throw new ApiError("telemetry_endpoint_refused", "The endpoint must be an https URL", 400);
  const current = memoryTelemetry(projectId);
  const last = collectors.get(projectId);
  const next: TelemetrySettings = {
    ...current,
    ...(last ? { lastStatus: last.status, lastError: last.error, lastAttemptAt: new Date().toISOString() } : {}),
    enabled: true,
    endpoint,
    headerNames: input.headers ? Object.keys(input.headers) : current.headerNames,
    exportedUntil: current.exportedUntil ?? new Date().toISOString(),
  };
  rows.set(projectId, next);
  return next;
}

export async function memoryDeleteTelemetry(projectId: string): Promise<TelemetrySettings> {
  await requireOwner(projectId);
  rows.delete(projectId);
  return OFF;
}

export async function memoryTestTelemetry(projectId: string): Promise<TelemetryTestResult> {
  await requireOwner(projectId);
  if (!rows.has(projectId)) throw new ApiError("telemetry_not_configured", "Set an endpoint first", 409);
  return collectors.get(projectId) ?? { status: 200, error: null };
}

/** The test hook's lever: the collector starts (or stops) failing, and the last delivery reads accordingly. */
export function memoryTelemetryCollector(projectId: string, answer: TelemetryTestResult | null): void {
  if (answer) collectors.set(projectId, answer);
  else collectors.delete(projectId);
  const row = rows.get(projectId);
  if (row) {
    const last = answer ?? { status: 200, error: null };
    rows.set(projectId, { ...row, lastStatus: last.status, lastError: last.error, lastAttemptAt: new Date().toISOString() });
  }
}
