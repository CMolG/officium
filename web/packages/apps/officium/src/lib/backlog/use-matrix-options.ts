"use client";

import { useEffect, useMemo, useState } from "react";

import { getBacklogRepository } from "./get-repository";
import type { MatrixOption } from "./role-repository";

/** Roles imported from the market into a project's matrix for one phase (JAVA-1925); empty while loading or when the read fails. */
export function useRoleOptions(projectId: string | undefined, phase: string): string[] {
  const repository = useMemo(() => getBacklogRepository(), []);
  const [read, setRead] = useState<{ projectId: string; options: MatrixOption[] } | null>(null);

  useEffect(() => {
    if (!projectId) return;
    let cancelled = false;
    repository.listMatrixOptions(projectId).then(
      (options) => !cancelled && setRead({ projectId, options }),
      () => undefined, // The picker still offers the catalog without them.
    );
    return () => {
      cancelled = true;
    };
  }, [repository, projectId]);

  if (!read || read.projectId !== projectId) return [];
  return read.options.filter((o) => o.kind === "role" && o.phase === phase).map((o) => o.key);
}
