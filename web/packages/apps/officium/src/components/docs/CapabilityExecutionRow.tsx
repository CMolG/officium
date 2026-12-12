import { Badge } from "@javadaba/ui";

import type { CapabilityExecution } from "../../lib/backlog/capability-execution-types";
import { formatDate } from "../../lib/backlog/format";

const minutes = (ms: number) => `${Math.max(1, Math.round(ms / 60000))} min`;

/**
 * One capability execution (JAVA-1839): what was used, by whom, and what it left. The artifact link is
 * text, never an anchor: it is third-party text, and only the member named in `canOpen` can open it.
 */
export function CapabilityExecutionRow({ execution, showCard }: { execution: CapabilityExecution; showCard: boolean }) {
  const { capability, approach, role, phase, ranBy, canOpen, artifactUrl, status, cost, costUnit, durationMs, createdAt, card } = execution;
  return (
    <li className="flex min-w-0 flex-col gap-1 rounded-[var(--radius-jd-md)] border border-[color:var(--jd-line)] p-3" data-testid="capability-execution">
      <div className="flex min-w-0 flex-row flex-wrap items-center gap-2">
        <span className="min-w-0 break-words text-sm font-semibold">{capability}</span>
        <Badge>{status}</Badge>
        {showCard && <span className="text-xs text-[color:var(--jd-muted)]">{card}</span>}
      </div>
      <p className="min-w-0 break-words text-xs text-[color:var(--jd-muted)]">
        {approach} · {role} · {phase} · @{ranBy.name} · {formatDate(createdAt)}
        {durationMs !== null && ` · ${minutes(durationMs)}`}
        {cost !== null && ` · ${cost} ${costUnit ?? ""}`}
      </p>
      {artifactUrl && (
        <p className="min-w-0 break-all text-xs" data-testid="capability-execution-artifact">
          {artifactUrl}
          {canOpen && <span className="text-[color:var(--jd-muted)]"> (only @{canOpen.name} can open it)</span>}
        </p>
      )}
    </li>
  );
}
