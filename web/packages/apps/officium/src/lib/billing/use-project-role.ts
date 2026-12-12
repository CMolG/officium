"use client";

import { useProjectList } from "../backlog/project-list";
import type { Role } from "../backlog/types";

/** The caller's role on one project; `null` until the project list has loaded, or when it is not there. */
export function useProjectRole(projectId: string): Role | null {
  const projects = useProjectList();
  return projects?.find((project) => project.id === projectId)?.role ?? null;
}
