import { Badge } from "@javadaba/ui";

import { formatDate } from "../../lib/backlog/format";
import type { SuiteTrend } from "../../lib/backlog/test-history-types";

export const seconds = (value: number) => (value >= 100 ? `${Math.round(value)} s` : `${value.toFixed(1)} s`);

const CARRIED_TITLE = "Carried: proven at an earlier commit, not run";

/** One suite: its latest time, its budget or median, and its recent runs as bars, oldest on the left.
 *  The verdict is words as well as color (interface-psychology #4). */
export function SuiteRow({ trend }: { trend: SuiteTrend }) {
  const latest = trend.latest;
  const oldestFirst = [...trend.points].reverse();
  const max = Math.max(...oldestFirst.map((point) => point.seconds), 1);
  // The verdict measures the latest PASSING run that ran, as the API does: a failed run is fast for
  // the wrong reason, and a carried one was not run.
  const measured = trend.points.find((point) => point.ok && !point.carried) ?? null;
  const byBudget = trend.rule === "budget" && trend.budgetSeconds != null;
  const delta =
    trend.median !== null && measured !== null && trend.median > 0
      ? Math.round(((measured.seconds - trend.median) / trend.median) * 100)
      : null;
  const first = trend.first ?? null;

  return (
    <li
      data-testid="suite-row"
      data-suite={trend.suite}
      className="flex flex-col gap-3 rounded-[var(--radius-jd-lg)] bg-[color:var(--jd-card)] p-4"
    >
      <div className="flex flex-col gap-2">
        <span className="min-w-0 break-all font-mono text-sm font-semibold">{trend.suite}</span>
        <div className="flex flex-row flex-wrap items-center gap-2">
          {trend.tier && (
            <Badge register="tag" tone="neutral" fill="subtle">
              <span data-testid="suite-tier">{trend.tier}</span>
            </Badge>
          )}
          {latest !== null && !latest.ok && (
            <Badge register="tag" tone="danger" fill="subtle">
              <span>Last run failed</span>
            </Badge>
          )}
          {trend.growing && (
            <Badge register="tag" tone="warning" fill="subtle">
              <span data-testid="suite-verdict">
                {byBudget && measured !== null
                  ? `Over budget: ${seconds(measured.seconds)} of ${seconds(trend.budgetSeconds ?? 0)}`
                  : `Getting slower${delta !== null ? `: +${delta}% vs median` : ""}`}
              </span>
            </Badge>
          )}
          {!trend.growing && (latest === null || latest.ok) && (
            <Badge register="tag" tone="success" fill="subtle">
              <span data-testid="suite-verdict">{byBudget ? "Within budget" : "Steady"}</span>
            </Badge>
          )}
        </div>
      </div>
      <div className="flex flex-row flex-wrap gap-x-6 gap-y-1 text-sm">
        <span>
          <span className="text-[color:var(--jd-muted)]">Latest </span>
          <span className="font-semibold">{latest ? (latest.carried ? "carried" : seconds(latest.seconds)) : "—"}</span>
        </span>
        {byBudget && (
          <span>
            <span className="text-[color:var(--jd-muted)]">Budget </span>
            <span className="font-semibold">{seconds(trend.budgetSeconds ?? 0)}</span>
          </span>
        )}
        <span>
          <span className="text-[color:var(--jd-muted)]">Recent median </span>
          <span className="font-semibold">{trend.median !== null ? seconds(trend.median) : "not enough runs yet"}</span>
        </span>
        {first !== null && measured !== null && first.startedAt !== measured.startedAt && (
          <span data-testid="suite-since-first">
            <span className="text-[color:var(--jd-muted)]">{`Since first run (${formatDate(first.startedAt)}) `}</span>
            <span className="font-semibold">{`${seconds(first.seconds)} → ${seconds(measured.seconds)}`}</span>
          </span>
        )}
        <span className="text-[color:var(--jd-muted)]">{`${trend.points.length} ${trend.points.length === 1 ? "run" : "runs"}`}</span>
      </div>
      <div
        role="img"
        aria-label={`${trend.suite}, oldest to newest: ${oldestFirst.map((point) => (point.carried ? "carried" : `${seconds(point.seconds)}${point.ok ? "" : " failed"}`)).join(", ")}`}
        className="flex h-10 flex-row items-end gap-0.5"
      >
        {oldestFirst.map((point) =>
          point.carried ? (
            <div
              key={`${point.ref}-${point.startedAt}`}
              data-carried="true"
              title={`${point.ref} · ${formatDate(point.startedAt)} · ${CARRIED_TITLE}`}
              className="h-full min-w-1 flex-1 rounded-t-sm border border-dashed border-[color:var(--jd-line)]"
            />
          ) : (
            <div
              key={`${point.ref}-${point.startedAt}`}
              title={`${point.ref} · ${formatDate(point.startedAt)} · ${seconds(point.seconds)}${point.ok ? "" : " · failed"}`}
              className={`min-w-1 flex-1 rounded-t-sm ${point.ok ? "bg-[color:var(--jd-ink)]/30" : "bg-destructive/70"}`}
              style={{ height: `${Math.max(4, (point.seconds / max) * 100)}%` }}
            />
          ),
        )}
      </div>
    </li>
  );
}
