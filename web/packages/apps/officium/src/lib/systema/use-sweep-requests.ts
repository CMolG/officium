import { useCallback, useEffect, useState } from "react";
import { isHidden } from "@javadaba/sdk/platform";

import { isPending, loadSweepRequests, NOBODY, requestSweep, type ListStatus, type Listing, type RunResult } from "./sweep-requests";

const POLL_MS = 5000;

type Read = { listing: Listing; status: ListStatus };

export type SweepRequests = { listing: Listing; status: ListStatus; retry: () => Promise<void>; run: (branch: string) => Promise<RunResult> };

/**
 * The sweep requests of a project. It polls every 5 s only while a request waits or runs, and skips a tick while the
 * page is hidden. `status` is loading until the first read answers; a failed first read is `error` (never "nobody
 * online"), and once a read has succeeded a failed poll keeps the last listing. `retry` reads once more.
 */
export function useSweepRequests(projectId: string): SweepRequests {
  const [read, setRead] = useState<Read>({ listing: NOBODY, status: "loading" });
  const refresh = useCallback(
    () =>
      loadSweepRequests(projectId).then(
        (listing) => setRead({ listing, status: "ready" }),
        () => setRead((prev) => (prev.status === "ready" ? prev : { listing: NOBODY, status: "error" })),
      ),
    [projectId],
  );
  const retry = useCallback(() => {
    setRead((prev) => (prev.status === "error" ? { listing: NOBODY, status: "loading" } : prev));
    return refresh();
  }, [refresh]);
  const waiting = read.listing.requests.some(isPending);
  useEffect(() => {
    void refresh();
  }, [refresh]);
  useEffect(() => {
    if (!waiting) return;
    const timer = setInterval(() => !isHidden() && void refresh(), POLL_MS);
    return () => clearInterval(timer);
  }, [waiting, refresh]);
  const run = useCallback(
    async (branch: string) => {
      const result = await requestSweep(projectId, branch);
      await refresh();
      return result;
    },
    [projectId, refresh],
  );
  return { ...read, retry, run };
}
