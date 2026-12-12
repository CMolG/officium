"use client";

import { useEffect, useState } from "react";

import type { CapabilityExecution } from "../../lib/backlog/capability-execution-types";
import type { BacklogRepository } from "../../lib/backlog/repository";
import { CapabilityExecutionRow } from "./CapabilityExecutionRow";

/**
 * The capability executions of the whole project (JAVA-1839): what agents and members reported using on
 * cards, newest first. Read-only: Officium runs nothing, a report arrives through MCP or the API.
 */
export function CapabilityExecutionsPanel({ projectId, repository }: { projectId: string; repository: BacklogRepository }) {
  const [rows, setRows] = useState<CapabilityExecution[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    repository.listCapabilityExecutions(projectId, { limit: 100 }).then(
      (next) => !cancelled && setRows(next),
      (err) => !cancelled && setError(err instanceof Error ? err.message : "Couldn't reach the Officium API."),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, repository]);

  return (
    <section aria-labelledby="capability-executions-heading" className="flex flex-col gap-4">
      <div className="flex min-w-0 flex-col gap-1">
        <h2 id="capability-executions-heading" className="text-xl font-bold">
          Capability executions
        </h2>
        <p className="max-w-prose text-sm text-[color:var(--jd-muted)]">
          Which capability each card used, with which approach and role, and what it left behind.
        </p>
      </div>
      {error && <p role="alert" className="text-sm">{error}</p>}
      {rows?.length === 0 && <p className="text-sm text-[color:var(--jd-muted)]">No capability was reported yet.</p>}
      <ul className="flex flex-col gap-2" data-testid="capability-executions">
        {rows?.map((row) => <CapabilityExecutionRow key={row.id} execution={row} showCard />)}
      </ul>
    </section>
  );
}
