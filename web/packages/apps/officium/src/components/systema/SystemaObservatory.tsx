"use client";

import { useEffect, useState } from "react";
import { useSearchParams } from "@javadaba/ui/navigation";
import { Button, EmptyState, ListRow, Text } from "@javadaba/ui";

import { MetaSystema } from "./MetaSystema";
import { useCopy } from "../../lib/i18n/use-copy";
import { loadControlBranches, scoresOfSnapshot, type ControlBranch } from "../../lib/systema/control-branches";
import { viewState, type Answer } from "../../lib/systema/view-state";

/**
 * The Observatory tab: the scores of the snapshot named by `?snapshot=`, read through the control-branches client. A
 * domain the snapshot did not score says "Not measured"; no score is drawn without a snapshot behind it.
 */
export function SystemaObservatory({ projectId }: { projectId: string }) {
  const copy = useCopy().systema.observatory;
  const snapshot = useSearchParams().get("snapshot");
  const [answer, setAnswer] = useState<Answer<ControlBranch>>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let cancelled = false;
    loadControlBranches(projectId).then(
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
  const scores = answer.status === "ready" ? scoresOfSnapshot(answer.value, snapshot) : [];
  const state = viewState(answer.status === "ready" ? { status: "ready", value: scores } : answer);

  return (
    <div className="flex flex-col gap-6 px-4 sm:px-6" data-testid="systema-observatory">
      <MetaSystema key={projectId} projectId={projectId} />
      {state === "loading" && <Text role="status">{copy.loading}</Text>}
      {state === "error" && (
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
      {state === "empty" && (
        <EmptyState title={snapshot ? copy.unmeasuredTitle : copy.noSnapshotTitle}>
          <span>{snapshot ? copy.unmeasuredBody : copy.noSnapshotBody}</span>
        </EmptyState>
      )}
      {state === "populated" && (
        <section aria-labelledby="observatory-scores" className="flex flex-col gap-2">
          <Text as="h2" id="observatory-scores" className="text-base font-bold">
            {copy.scoresTitle}
          </Text>
          <ul className="m-0 flex list-none flex-col gap-2 p-0">
            {scores.map((score) => (
              <li key={score.domain}>
                <ListRow className="flex-col items-start gap-0.5">
                  <Text className="text-sm font-semibold">{score.domain}</Text>
                  <Text className="text-sm" data-testid="observatory-score">
                    {score.score === null ? copy.notMeasured : score.score}
                  </Text>
                </ListRow>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
