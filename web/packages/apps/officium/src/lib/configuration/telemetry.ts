import { memoryDeleteTelemetry, memorySetTelemetry, memoryTelemetry, memoryTestTelemetry } from "./memory-telemetry";
import { MEMORY_BACKEND, projectRequest } from "./project-api";

/**
 * `GET`/`PUT`/`DELETE /projects/{id}/telemetry` and `POST .../telemetry/test` (JAVA-2160): where a project exports its
 * agent runs as OpenTelemetry traces. Off until the owner sets an endpoint. Header values are never returned.
 */
export interface TelemetrySettings {
  enabled: boolean;
  endpoint: string | null;
  headerNames: string[];
  exportedUntil: string | null;
  lastAttemptAt: string | null;
  lastStatus: number | null;
  lastError: string | null;
}

/** What the collector answered to a test batch: `status` 0 means it never answered. */
export interface TelemetryTestResult {
  status: number;
  error: string | null;
}

/** `headers` omitted keeps the stored ones; an empty map clears them. */
export interface TelemetryInput {
  endpoint: string;
  headers?: Record<string, string>;
}

export async function getTelemetry(projectId: string): Promise<TelemetrySettings> {
  if (MEMORY_BACKEND) return memoryTelemetry(projectId);
  return projectRequest<TelemetrySettings>(`/projects/${projectId}/telemetry`);
}

export async function setTelemetry(projectId: string, input: TelemetryInput): Promise<TelemetrySettings> {
  if (MEMORY_BACKEND) return memorySetTelemetry(projectId, input);
  return projectRequest<TelemetrySettings>(`/projects/${projectId}/telemetry`, { method: "PUT", body: JSON.stringify(input) });
}

export async function deleteTelemetry(projectId: string): Promise<TelemetrySettings> {
  if (MEMORY_BACKEND) return memoryDeleteTelemetry(projectId);
  return projectRequest<TelemetrySettings>(`/projects/${projectId}/telemetry`, { method: "DELETE" });
}

export async function testTelemetry(projectId: string): Promise<TelemetryTestResult> {
  if (MEMORY_BACKEND) return memoryTestTelemetry(projectId);
  return projectRequest<TelemetryTestResult>(`/projects/${projectId}/telemetry/test`, { method: "POST" });
}
