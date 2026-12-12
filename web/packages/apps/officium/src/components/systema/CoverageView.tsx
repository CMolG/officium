"use client";

import { useEffect, useState } from "react";
import { useSearchParams } from "@javadaba/ui/navigation";
import { Badge, Button, EmptyState, Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import { loadControlBranches } from "../../lib/systema/control-branches";
import { loadCoverage, type CoverageAnswer } from "../../lib/systema/coverage";
import { figuresOf } from "../../lib/systema/coverage-report";
import { loadSweeps } from "../../lib/systema/verdicts";
import { CoverageFigures } from "./CoverageFigures";
import { GateCard } from "./GateCard";
import { ModuleTable } from "./ModuleTable";

type Loaded = { status: "loading" } | { status: "error" } | { status: "ready"; answer: CoverageAnswer | null };

/** Systema > Coverage: the chosen snapshot's gate, figures and per-module table. Read only, and advisory. */
export function CoverageView({ projectId }: { projectId: string }) {
  const copy = useCopy().systema.coverage;
  const requested = useSearchParams().get("snapshot");
  const [loaded, setLoaded] = useState<Loaded>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let cancelled = false;
    Promise.all([loadControlBranches(projectId), loadSweeps(projectId)])
      .then(([list, sweeps]) => loadCoverage(projectId, list.map((b) => ({ ...b, sweep: sweeps[b.name] ?? b.sweep })), requested))
      .then(
        (answer) => !cancelled && setLoaded({ status: "ready", answer }),
        () => !cancelled && setLoaded({ status: "error" }),
      );
    return () => {
      cancelled = true;
    };
  }, [projectId, requested, attempt]);
  const retry = () => {
    setLoaded({ status: "loading" });
    setAttempt((n) => n + 1);
  };
  const answer = loaded.status === "ready" ? loaded.answer : null;
  const report = answer?.report ?? null;
  return (
    <div className="officium-rise flex h-full min-h-0 w-full flex-col gap-4 overflow-y-auto py-6" data-testid="coverage">
      <header className="flex flex-row flex-wrap items-center gap-x-3 gap-y-1 px-4 sm:px-6">
        <h1 className="font-[family-name:var(--font-jd-display)] text-[28px] font-bold leading-none">{copy.title}</h1>
        <Badge register="tag" tone="neutral" fill="subtle" size="xs">
          <Text>{copy.readOnly}</Text>
        </Badge>
        <Text as="p" className="basis-full text-sm text-[color:var(--jd-muted)] lg:basis-auto lg:flex-1">
          {copy.lede}
        </Text>
      </header>
      <div className="flex min-w-0 flex-col gap-4 px-4 sm:px-6">
        {loaded.status === "loading" && <Text role="status">{copy.loading}</Text>}
        {loaded.status === "error" && (
          <EmptyState
            title={copy.errorTitle}
            action={
              <Button type="button" register="ui" onClick={retry} className="min-h-11">
                {copy.retry}
              </Button>
            }
          >
            <span>{copy.errorBody}</span>
          </EmptyState>
        )}
        {loaded.status === "ready" && !answer && (
          <EmptyState title={copy.noSnapshotTitle}>
            <span>{copy.noSnapshotBody}</span>
          </EmptyState>
        )}
        {answer && !report && (
          <EmptyState title={copy.unmeasuredTitle}>
            <span>
              {copy.unmeasuredLead}
              <code>{copy.measureCommand}</code>
              {copy.unmeasuredTail}
            </span>
          </EmptyState>
        )}
        {answer && report && (
          <>
            <GateCard gate={answer.gate} />
            <CoverageFigures figures={figuresOf(report)} measured={report.modules.filter((m) => m.measured).length} total={report.modules.length} />
            <Text as="p" className="text-xs text-[color:var(--jd-muted)]" data-testid="advisory">
              {copy.advisory}
            </Text>
            {report.truncated > 0 && (
              <Text as="p" className="text-xs text-[color:var(--jd-muted)]" data-testid="truncated">
                {copy.table.quality.more(report.truncated)}
              </Text>
            )}
            <ModuleTable rows={report.modules} />
          </>
        )}
      </div>
    </div>
  );
}
