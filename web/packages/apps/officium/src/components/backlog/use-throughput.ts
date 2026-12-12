"use client";

import { useEffect, useState } from "react";

import { throughput, type Throughput } from "../../lib/backlog/forecast";
import type { BacklogRepository } from "../../lib/backlog/repository";

/**
 * The project's pace from compact sprint inputs (card://JAVA-2743), read only when a sprint exists.
 * A card's last update is when it was finished, since a Done card is not edited again. Null while it reads, when the
 * read fails, and with too little history: the view then prints no forecast.
 */
export function useThroughput(projectId: string, repository: BacklogRepository, enabled: boolean): Throughput | null {
  const [read, setRead] = useState<{ projectId: string; rate: Throughput | null } | null>(null);
  useEffect(() => {
    if (!enabled) return;
    let live = true;
    repository.getThroughput(projectId).then(
      (finished) => live && setRead({ projectId, rate: throughput(finished, new Date()) }),
      () => live && setRead({ projectId, rate: null }),
    );
    return () => { live = false; };
  }, [projectId, repository, enabled]);
  return enabled && read?.projectId === projectId ? read.rate : null;
}
