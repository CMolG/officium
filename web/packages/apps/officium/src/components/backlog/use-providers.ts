"use client";

import { useEffect, useMemo, useState } from "react";

import { getBacklogRepository } from "../../lib/backlog/get-repository";
import { readMeta } from "../../lib/backlog/meta-cache";
import { CLAUDE_CODE_ENTRY } from "../../lib/backlog/providers";
import type { ProviderEntry } from "../../lib/backlog/role-matrix-types";

/** The providers a run config may name (card://JAVA-2227); Claude Code alone until the board answers, or on a server that predates them. */
export function useProviders(): readonly ProviderEntry[] {
  const repository = useMemo(() => getBacklogRepository(), []);
  const [providers, setProviders] = useState<readonly ProviderEntry[]>([CLAUDE_CODE_ENTRY]);
  useEffect(() => {
    let cancelled = false;
    readMeta(repository).then(
      (meta) => !cancelled && meta.providers?.length && setProviders(meta.providers),
      () => undefined,
    );
    return () => {
      cancelled = true;
    };
  }, [repository]);
  return providers;
}
