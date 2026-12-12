"use client";

import { useCallback, useEffect, useRef, useState } from "react";

import type { BacklogRepository } from "../../lib/backlog/repository";
import type { HeartbeatDevice } from "../../lib/backlog/types";
import { useNow } from "../../lib/docs/use-now";

export function useHeartbeatDevices(repository: BacklogRepository) {
  const [devices, setDevices] = useState<HeartbeatDevice[] | null>(null);
  const [readError, setReadError] = useState<string | null>(null);
  const pending = useRef<Promise<HeartbeatDevice[]> | null>(null);

  const refresh = useCallback(async () => {
    const request = repository.listHeartbeatDevices();
    pending.current = request;
    try {
      const list = await request;
      if (pending.current === request) {
        setDevices(list);
        setReadError(null);
      }
    } catch (error) {
      if (pending.current === request) setReadError(error instanceof Error ? error.message : "Couldn't reach the Officium API.");
    } finally {
      if (pending.current === request) pending.current = null;
    }
  }, [repository]);

  // A poll shares an outstanding read. Issuing or revoking a token starts a fresh read that supersedes it.
  const poll = useCallback(() => {
    if (!pending.current) void refresh();
  }, [refresh]);
  useEffect(() => () => { pending.current = null; }, [repository]);
  const now = useNow(30_000, poll);
  return { devices, readError, refresh, now };
}
