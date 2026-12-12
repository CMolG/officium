"use client";

import { useCallback, useId, useMemo, useState } from "react";

import { Button, Input, Note, Select, Text } from "@javadaba/ui";

import { getBacklogRepository } from "../../lib/backlog/get-repository";
import type { Sprint } from "../../lib/backlog/types";
import { currentIsoWeek, isoWeekToRange } from "../../lib/backlog/format";
import { FIELD_SELECT } from "../../lib/field-select";
import { MetricsComparison } from "./MetricsComparison";
import { usePeriodReport, type MetricsQuery } from "./use-period-report";

type CompareMode = "week" | "sprint";
type Comparison = readonly [MetricsQuery, MetricsQuery];

export function ComparePeriods({ projectId, sprints }: { projectId: string; sprints: Sprint[] }) {
  const repository = useMemo(() => getBacklogRepository(), []);
  const [compareMode, setCompareMode] = useState<CompareMode>("week");
  const [weekA, setWeekA] = useState(currentIsoWeek);
  const [weekB, setWeekB] = useState(currentIsoWeek);
  const [sprintA, setSprintA] = useState<string | null>(null);
  const [sprintB, setSprintB] = useState<string | null>(null);
  const [query, setQuery] = useState<Comparison | null>(null);
  const selectionHintId = useId();

  const read = useCallback(async (id: string, [a, b]: Comparison) => (
    Promise.all([repository.getMetrics(id, a), repository.getMetrics(id, b)])
  ), [repository]);
  const { report, status, retry, canRetry } = usePeriodReport(projectId, query, read);
  const sprintOptions = sprints.map((s) => ({ value: s.id, label: s.name }));
  const queryFor = (week: string, sprintId: string | null): MetricsQuery | null => {
    if (compareMode === "week") {
      // Some browsers render a plain text field for type="week".
      return /^\d{4}-W(?:0[1-9]|[1-4]\d|5[0-3])$/.test(week) ? isoWeekToRange(week) : null;
    }
    return sprintId && sprints.some((sprint) => sprint.id === sprintId) ? { sprintId } : null;
  };
  const qa = queryFor(weekA, sprintA);
  const qb = queryFor(weekB, sprintB);
  const incomplete = !qa || !qb;
  const selectionDescription = incomplete ? selectionHintId : undefined;

  return (
    <div className="flex min-w-0 flex-col gap-4 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-4">
      <div className="flex min-w-0 flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-end">
        <Select
          aria-label="Comparison mode"
          value={compareMode}
          onChange={(v) => setCompareMode(v as CompareMode)}
          options={[{ value: "week", label: "Week" }, { value: "sprint", label: "Sprint" }]}
          className={`${FIELD_SELECT} sm:w-auto sm:min-h-11`}
          touchOptionTargets
        />
        {compareMode === "week" ? (
          <>
            <label className="flex min-w-0 flex-col gap-1">
              <Text className="text-xs font-bold uppercase text-[color:var(--jd-muted)]">Period A</Text>
              <Input type="week" value={weekA} onChange={(e) => setWeekA(e.target.value)} aria-describedby={selectionDescription} />
            </label>
            <label className="flex min-w-0 flex-col gap-1">
              <Text className="text-xs font-bold uppercase text-[color:var(--jd-muted)]">Period B</Text>
              <Input type="week" value={weekB} onChange={(e) => setWeekB(e.target.value)} aria-describedby={selectionDescription} />
            </label>
          </>
        ) : (
          <>
            <Select aria-label="Period A" value={sprintA} onChange={setSprintA} placeholder="Sprint A" options={sprintOptions}
              className={`${FIELD_SELECT} sm:w-auto sm:min-h-11`} disabled={sprints.length === 0} touchOptionTargets />
            <Select aria-label="Period B" value={sprintB} onChange={setSprintB} placeholder="Sprint B" options={sprintOptions}
              className={`${FIELD_SELECT} sm:w-auto sm:min-h-11`} disabled={sprints.length === 0} touchOptionTargets />
          </>
        )}
        <Button type="button" register="ui" size="sm" className="min-h-11"
          disabled={incomplete} aria-describedby={selectionDescription} onClick={() => {
            if (qa && qb) setQuery([qa, qb]);
          }}>
          <Text>Compare</Text>
        </Button>
      </div>
      {incomplete && (
        <Text id={selectionHintId} className="text-sm text-[color:var(--jd-muted)]">
          {compareMode === "week" ? "Choose a week for both periods."
            : sprints.length > 0 ? "Choose a sprint for both periods." : "No sprints are available. Choose Week to compare two periods."}
        </Text>
      )}

      <p className={status === "pending" ? "text-sm text-[color:var(--jd-muted)]" : "sr-only"} role="status">
        {status === "pending" && "Loading the comparison…"}
        {status === "success" && "Comparison loaded."}
      </p>
      {canRetry && (
        <div className="flex flex-col items-start gap-2">
          {status === "error" && <Note tone="danger">Couldn't load the comparison. Check your connection and try again.</Note>}
          <Button type="button" register="ui" variant="outline" size="sm" className="min-h-11"
            busy={status === "pending"} aria-disabled={status === "pending" || undefined} onClick={retry}>
            <Text>{status === "pending" ? "Retrying…" : status === "error" ? "Try again" : "Refresh comparison"}</Text>
          </Button>
        </div>
      )}
      {report && <MetricsComparison a={report[0]} b={report[1]} />}
    </div>
  );
}
