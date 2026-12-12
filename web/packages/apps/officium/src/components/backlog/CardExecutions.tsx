"use client";

import { useEffect, useState } from "react";

import type { CapabilityExecution } from "../../lib/backlog/capability-execution-types";
import type { BacklogRepository } from "../../lib/backlog/repository";
import { CapabilityExecutionRow } from "../docs/CapabilityExecutionRow";

/** The capabilities used on this card (JAVA-1839); nothing renders until one was reported. */
export function CardExecutions({ projectId, repository, cardKey }: { projectId: string; repository: BacklogRepository; cardKey: string }) {
  const [rows, setRows] = useState<CapabilityExecution[]>([]);

  useEffect(() => {
    let cancelled = false;
    repository.listCapabilityExecutions(projectId, { card: cardKey, limit: 20 }).then(
      (next) => !cancelled && setRows(next),
      () => !cancelled && setRows([]),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, repository, cardKey]);

  if (rows.length === 0) return null;
  return (
    <div data-testid="card-executions">
      <h3 className="mb-1 text-xs font-bold uppercase text-[color:var(--jd-muted)]">Capabilities used</h3>
      <ul className="flex flex-col gap-2">
        {rows.map((row) => <CapabilityExecutionRow key={row.id} execution={row} showCard={false} />)}
      </ul>
    </div>
  );
}
