import { useEffect, useEffectEvent, useMemo, useState } from "react";

import type { BacklogRepository } from "../../lib/backlog/repository";

export type MetricsQuery = Parameters<BacklogRepository["getMetrics"]>[1];

interface Attempt<Query> {
  projectId: string;
  query: Query | null;
  revision: number;
}

type Outcome<Report> = { kind: "success"; report: Report } | { kind: "error" };

interface Snapshot<Query, Report> {
  attempt: Attempt<Query>;
  outcome: Outcome<Report>["kind"];
  report: Report | null;
  retryable: boolean;
}

/** Keep the last complete report while the current submission settles. */
export function usePeriodReport<Query, Report>(
  projectId: string,
  query: Query | null,
  read: (projectId: string, query: Query) => Promise<Report>,
) {
  const [revision, setRevision] = useState(0);
  const attempt = useMemo(() => ({ projectId, query, revision }), [projectId, query, revision]);
  const [snapshot, setSnapshot] = useState<Snapshot<Query, Report> | null>(null);

  const settle = useEffectEvent((completed: Attempt<Query>, outcome: Outcome<Report>) => {
    // The effect cleanup covers unmount. This check also covers a new render before cleanup runs.
    if (completed !== attempt) return;
    setSnapshot((previous) => ({
      attempt: completed,
      outcome: outcome.kind,
      retryable: outcome.kind === "error" || (previous?.attempt.projectId === completed.projectId
        && previous.attempt.query === completed.query && previous.retryable),
      report: outcome.kind === "success" ? outcome.report
        : previous?.attempt.projectId === completed.projectId ? previous.report : null,
    }));
  });

  useEffect(() => {
    if (attempt.query === null) return;
    let cancelled = false;
    void read(attempt.projectId, attempt.query).then(
      (report) => {
        if (!cancelled) settle(attempt, { kind: "success", report });
      },
      () => {
        if (!cancelled) settle(attempt, { kind: "error" });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [attempt, read]);

  return {
    report: snapshot?.attempt.projectId === projectId ? snapshot.report : null,
    status: query === null ? "idle" : snapshot?.attempt === attempt ? snapshot.outcome : "pending",
    canRetry: snapshot?.attempt.projectId === projectId && snapshot.attempt.query === query && snapshot.retryable,
    retry: () => setRevision((value) => value + 1),
  } as const;
}
