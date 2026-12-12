"use client";

import { useEffect, useState } from "react";
import { Button, EmptyState, Text } from "@javadaba/ui";

import { HistoryChart } from "./HistoryChart";
import { useCopy } from "../../lib/i18n/use-copy";
import { loadHistory, type HistoryEntry } from "../../lib/systema/verdicts";
import { viewState, type Answer } from "../../lib/systema/view-state";

/** The merged branches, newest first, each with the scores its sweep measured (the next branch's baseline). */
export function MergedHistory({ projectId }: { projectId: string }) {
  const copy = useCopy().systema.history;
  const [answer, setAnswer] = useState<Answer<HistoryEntry>>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let cancelled = false;
    loadHistory(projectId).then(
      (value) => !cancelled && setAnswer({ status: "ready", value }),
      () => !cancelled && setAnswer({ status: "error" }),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, attempt]);
  const retry = () => {
    setAnswer({ status: "loading" });
    setAttempt((n) => n + 1);
  };
  const state = viewState(answer);
  return (
    <section className="flex flex-col gap-2" aria-label={copy.title} data-testid="merged-history">
      <h2 className="text-base font-semibold">{copy.title}</h2>
      {state === "loading" && <Text role="status">{copy.loading}</Text>}
      {state === "error" && (
        <EmptyState
          title={copy.errorTitle}
          action={
            <Button type="button" register="ui" className="min-h-11" onClick={retry}>
              {copy.retry}
            </Button>
          }
        >
          <span>{copy.errorBody}</span>
        </EmptyState>
      )}
      {state === "empty" && <Text className="text-sm text-[color:var(--jd-muted)]">{copy.empty}</Text>}
      {state === "populated" && answer.status === "ready" && (
        <>
        <HistoryChart entries={answer.value} label={copy.chart} />
        <table className="w-full table-fixed text-left text-sm">
          <thead>
            <tr>
              <th scope="col">{copy.branch}</th>
              <th scope="col">{copy.merged}</th>
              <th scope="col">{copy.scores}</th>
            </tr>
          </thead>
          <tbody>
            {answer.value.map((h) => (
              <tr key={h.sweepId} data-testid="history-row">
                <td className="break-words [overflow-wrap:anywhere]">{h.name}</td>
                <td>{h.mergedAt.slice(0, 10)}</td>
                <td>
                  {h.scores
                    .filter((s) => s.score !== null)
                    .map((s) => `${s.domain} ${s.score}`)
                    .join(", ") || copy.notMeasured}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        </>
      )}
    </section>
  );
}
