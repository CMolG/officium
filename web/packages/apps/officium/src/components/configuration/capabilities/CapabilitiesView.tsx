"use client";
import { CapabilitiesProject } from "./CapabilitiesProject";

export function CapabilitiesView({ projectId }: { projectId: string }) {
  return <CapabilitiesProject key={projectId} projectId={projectId} />;
}
