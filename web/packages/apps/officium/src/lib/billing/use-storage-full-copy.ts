"use client";

import { useEffect, useState } from "react";

import { getBacklogRepository } from "../backlog/get-repository";
import { IS_LOCAL } from "../edition";
import { planAtCap, storageFullCopy, type StorageFullCopy } from "./storage-full";
import { useProjectRole } from "./use-project-role";

/**
 * The sentence and action for a refusal that carries no `storage` body (a comment, a file, an import, a kept
 * history line): the role comes from the project list, and whether the owner has a plan from the caller's own
 * usage, which is the owner's when the caller is the owner. A member never sees an action, so it reads nothing ([[JAVA-1008]]).
 */
export function useStorageFullCopy(projectId: string): StorageFullCopy {
  const role = useProjectRole(projectId);
  const [planBytes, setPlanBytes] = useState(0);
  useEffect(() => {
    if (role !== "owner" || IS_LOCAL) return;
    let live = true;
    getBacklogRepository().getUsage().then((usage) => live && setPlanBytes(usage.planBytes), () => undefined);
    return () => {
      live = false;
    };
  }, [role]);
  return storageFullCopy(role, planBytes > 0, planAtCap(planBytes));
}
