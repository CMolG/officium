"use client";

import { useCallback, useId, useMemo, useState } from "react";

import { Button, Input, Note, Select, Text } from "@javadaba/ui";

import { getBacklogRepository } from "../../lib/backlog/get-repository";
import type { Sprint } from "../../lib/backlog/types";
import { formatMetricsPeriod, todayISO } from "../../lib/backlog/format";
import { FIELD_SELECT } from "../../lib/field-select";
import { ComparePeriods } from "./ComparePeriods";
import { MetricsSummary } from "./MetricsSummary";
import { usePeriodReport, type MetricsQuery } from "./use-period-report";

type PeriodMode = "range" | "sprint";

export function MetricsPanel({ projectId, sprints }: { projectId: string; sprints: Sprint[] }) {
  const repository = useMemo(() => getBacklogRepository(), []);
  const [mode, setMode] = useState<PeriodMode>("range");
  const [range, setRange] = useState(() => {
    const to = todayISO();
    return { from: `${to.slice(0, 8)}01`, to };
  });
  const [from, setFrom] = useState(range.from);
  const [to, setTo] = useState(range.to);
  const [sprintId, setSprintId] = useState<string | null>(null);
  const [comparing, setComparing] = useState(false);
  const rangeHintId = useId();

  const selectedSprint = sprints.find((s) => s.id === sprintId)
    ?? sprints.find((s) => s.state === "active") ?? sprints[0];
  const chosenSprintId = selectedSprint?.id;
  const query = useMemo<MetricsQuery | null>(() => {
    if (mode === "range") return range;
    return chosenSprintId ? { sprintId: chosenSprintId } : null;
  }, [mode, range, chosenSprintId]);
  const read = useCallback((id: string, period: MetricsQuery) => repository.getMetrics(id, period), [repository]);
  const { report, status, retry, canRetry } = usePeriodReport(projectId, query, read);

  const rangeHint = !from || !to ? "Choose both dates." : from > to ? "Choose an end date on or after the start date." : null;
  const periodLabel = query && "from" in query ? formatMetricsPeriod(query) : selectedSprint?.name;
  const sprintOptions = sprints.map((s) => ({ value: s.id, label: s.name }));

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <div className="flex min-w-0 flex-col gap-3 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-3">
        <div className="flex min-w-0 flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-end">
          <Select
            aria-label="Period"
            value={mode}
            onChange={(v) => setMode(v as PeriodMode)}
            options={[{ value: "range", label: "Date range" }, { value: "sprint", label: "Sprint" }]}
            className={`${FIELD_SELECT} sm:w-auto sm:min-h-11`}
            touchOptionTargets
          />
          {mode === "range" ? (
            <>
              <label className="flex min-w-0 flex-col gap-1">
                <Text className="text-xs font-bold uppercase text-[color:var(--jd-muted)]">From</Text>
                <Input type="date" value={from} onChange={(e) => setFrom(e.target.value)}
                  aria-describedby={rangeHint ? rangeHintId : undefined} />
              </label>
              <label className="flex min-w-0 flex-col gap-1">
                <Text className="text-xs font-bold uppercase text-[color:var(--jd-muted)]">To</Text>
                <Input type="date" value={to} onChange={(e) => setTo(e.target.value)}
                  aria-describedby={rangeHint ? rangeHintId : undefined} />
              </label>
              <Button type="button" register="ui" variant="outline" size="sm" className="min-h-11"
                disabled={rangeHint !== null} aria-describedby={rangeHint ? rangeHintId : undefined}
                onClick={() => setRange({ from, to })}>
                <Text>Apply</Text>
              </Button>
            </>
          ) : (
            <Select aria-label="Sprint" value={chosenSprintId ?? null} onChange={setSprintId}
              placeholder="Pick a sprint" options={sprintOptions} className={`${FIELD_SELECT} sm:w-auto sm:min-h-11`}
              disabled={!chosenSprintId} touchOptionTargets />
          )}
          <Button type="button" register="ui" variant="ghost" size="sm" className="min-h-11 sm:ml-auto"
            onClick={() => setComparing((value) => !value)} aria-expanded={comparing}>
            <Text>{comparing ? "Hide comparison" : "Compare two periods"}</Text>
          </Button>
        </div>
        {mode === "range" && rangeHint && <Text id={rangeHintId} className="text-sm text-[color:var(--jd-muted)]">{rangeHint}</Text>}
        {mode === "sprint" && !chosenSprintId && (
          <Text className="text-sm text-[color:var(--jd-muted)]">No sprints are available. Choose Date range to run a report.</Text>
        )}
      </div>

      <p className={status === "pending" ? "text-sm text-[color:var(--jd-muted)]" : "sr-only"} role="status">
        {status === "pending" && `Loading metrics for ${periodLabel}…`}
        {status === "success" && report && `Metrics loaded for ${formatMetricsPeriod(report.period)}.`}
      </p>
      {canRetry && (
        <div className="flex flex-col items-start gap-2">
          {status === "error" && <Note tone="danger">Couldn't load metrics for {periodLabel}. Check your connection and try again.</Note>}
          <Button type="button" register="ui" variant="outline" size="sm" className="min-h-11"
            busy={status === "pending"} aria-disabled={status === "pending" || undefined} onClick={retry}>
            <Text>{status === "pending" ? "Retrying…" : status === "error" ? "Try again" : "Refresh metrics"}</Text>
          </Button>
        </div>
      )}

      {comparing && <ComparePeriods projectId={projectId} sprints={sprints} />}
      {report && <MetricsSummary metrics={report} projectId={projectId} />}
    </div>
  );
}
