"use client";

import { useCallback, useEffect, useRef, useState } from "react";

import type { BacklogRepository } from "../../lib/backlog/repository";

export type WakeReasonRead =
  | { state: "loading" }
  | { state: "error" }
  | { state: "ready"; names: readonly string[] };

/** Read on dialog mount and catch up on settings changes through the board's shared stream. */
export function useWakeReasonNames(projectId: string, repository: Pick<BacklogRepository, "getWakeReasons" | "subscribe">) {
  const [result, setResult] = useState<WakeReasonRead>({ state: "loading" });
  const latest = useRef(0);

  const read = useCallback(() => {
    const request = ++latest.current;
    return repository.getWakeReasons(projectId).then(
      ({ reasons }) => {
        if (request !== latest.current) return null;
        const names = reasons.map(({ name }) => name);
        setResult({ state: "ready", names });
        return names;
      },
      () => {
        if (request === latest.current) setResult({ state: "error" });
        return null;
      },
    );
  }, [projectId, repository]);

  const refresh = useCallback(() => {
    setResult({ state: "loading" });
    return read();
  }, [read]);

  useEffect(() => {
    const unsubscribe = repository.subscribe(projectId, (event) => {
      if (event.type === "project.wakeReasons" || event.type === "stream.ready") void refresh();
    });
    void read();
    return () => {
      latest.current += 1;
      unsubscribe();
    };
  }, [projectId, repository, read, refresh]);

  return { result, read: refresh };
}
