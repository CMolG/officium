import { projectRequest } from "./project-api";

export interface ProjectCapability {
  source: "catalog" | "project";
  id: string;
  revision: number;
  manifest: Record<string, unknown>;
}
export interface CapabilityError {
  path: string;
  message: string;
}
export const listProjectCapabilities = (projectId: string) =>
  projectRequest<{ items: ProjectCapability[] }>(
    `/projects/${encodeURIComponent(projectId)}/capabilities`,
    { signal: AbortSignal.timeout(15000) },
  );
export const saveProjectCapability = (
  projectId: string,
  manifest: Record<string, unknown>,
) =>
  projectRequest<ProjectCapability>(
    `/projects/${encodeURIComponent(projectId)}/capabilities`,
    {
      signal: AbortSignal.timeout(15000),
      method: "POST",
      body: JSON.stringify({ manifest }),
    },
  );
