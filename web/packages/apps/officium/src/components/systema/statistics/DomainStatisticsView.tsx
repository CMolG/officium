"use client";

import { useEffect, useState } from "react";
import { useSearchParams } from "@javadaba/ui/navigation";
import { Button, EmptyState, Text } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";
import { loadControlBranches } from "../../../lib/systema/control-branches";
import { loadStatistics, STATISTICS_DOMAINS, type StatisticsAnswer } from "../../../lib/systema/statistics";
import { loadSweeps } from "../../../lib/systema/verdicts";
import { DomainHeader } from "./DomainHeader";
import { HighlightsInsights } from "./HighlightsInsights";
import { ModifierList } from "./ModifierList";
import { SubMetricBars } from "./SubMetricBars";

type Loaded = { status: "loading" } | { status: "error" } | { status: "ready"; answer: StatisticsAnswer | null };

/** Systema > Statistics > [domain]: the chosen snapshot's score for one domain, and what it rests on. Every domain reuses it. */
export function DomainStatisticsView({ projectId, domain }: { projectId: string; domain: string }) {
  const copy = useCopy().systema.statistics;
  const requested = useSearchParams().get("snapshot");
  const known = (STATISTICS_DOMAINS as readonly string[]).includes(domain);
  const [loaded, setLoaded] = useState<Loaded>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    if (!known) return;
    let cancelled = false;
    Promise.all([loadControlBranches(projectId), loadSweeps(projectId)])
      .then(([list, sweeps]) => loadStatistics(projectId, list.map((b) => ({ ...b, sweep: sweeps[b.name] ?? b.sweep })), requested, domain))
      .then(
        (answer) => !cancelled && setLoaded({ status: "ready", answer }),
        () => !cancelled && setLoaded({ status: "error" }),
      );
    return () => {
      cancelled = true;
    };
  }, [projectId, requested, domain, known, attempt]);
  const retry = () => {
    setLoaded({ status: "loading" });
    setAttempt((n) => n + 1);
  };
  const answer = loaded.status === "ready" ? loaded.answer : null;
  const stats = answer?.statistics ?? null;
  return (
    <div className="officium-rise flex h-full min-h-0 w-full flex-col gap-4 overflow-y-auto py-6" data-testid="statistics">
      <DomainHeader domain={domain} snapshotId={answer?.snapshotId ?? null} score={stats?.score ?? null} />
      <div className="flex min-w-0 flex-col gap-4 px-4 sm:px-6">
        {!known && (
          <EmptyState title={copy.unknownTitle}>
            <span>{copy.unknownBody}</span>
          </EmptyState>
        )}
        {known && loaded.status === "loading" && <Text role="status">{copy.loading}</Text>}
        {known && loaded.status === "error" && (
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
        {known && loaded.status === "ready" && !answer && (
          <EmptyState title={copy.noSnapshotTitle}>
            <span>{copy.noSnapshotBody}</span>
          </EmptyState>
        )}
        {answer && !stats && (
          <EmptyState title={copy.unmeasuredTitle}>
            <span>{copy.unmeasuredBody}</span>
          </EmptyState>
        )}
        {stats && (
          <>
            <SubMetricBars rows={stats.subMetrics} />
            <ModifierList rows={stats.modifiers} />
            <HighlightsInsights projectId={projectId} domain={domain} highlights={stats.highlights} insights={stats.insights} />
          </>
        )}
      </div>
    </div>
  );
}
