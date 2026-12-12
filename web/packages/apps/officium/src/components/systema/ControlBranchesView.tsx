"use client";

import { useEffect, useState } from "react";
import { useSearchParams } from "@javadaba/ui/navigation";
import { Badge, Button, EmptyState, Text } from "@javadaba/ui";

import { useProjectRole } from "../../lib/billing/use-project-role";
import { useCopy } from "../../lib/i18n/use-copy";
import { loadSweeps } from "../../lib/systema/verdicts";
import { loadControlBranches, snapshotIdOf, type ControlBranch } from "../../lib/systema/control-branches";
import { useSweepRequests } from "../../lib/systema/use-sweep-requests";
import { viewState, type Answer } from "../../lib/systema/view-state";
import { BranchList } from "./BranchList";
import { MergedHistory } from "./MergedHistory";
import { SnapshotSelector } from "./SnapshotSelector";

function shown(branches: ControlBranch[], snapshot: string | null): ControlBranch[] {
  return snapshot ? branches.filter((b) => snapshotIdOf(b) === snapshot) : branches;
}

/**
 * Systema > Control branches: every control branch Systema watches, with the baseline snapshot taken where it forked
 * from `main`. A branch is recorded by `autoloop start --target` or by `systema open`; this page only reads.
 */
export function ControlBranchesView({ projectId }: { projectId: string }) {
  const copy = useCopy().systema.controlBranches;
  const [answer, setAnswer] = useState<Answer<ControlBranch>>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  const sweepRequests = useSweepRequests(projectId);
  const canEdit = useProjectRole(projectId) !== "viewer";
  const sweeps = { ...sweepRequests, canEdit };
  const snapshot = useSearchParams().get("snapshot");
  useEffect(() => {
    let cancelled = false;
    Promise.all([loadControlBranches(projectId), loadSweeps(projectId)]).then(
      ([list, sweeps]) => !cancelled && setAnswer({ status: "ready", value: list.map((b) => ({ ...b, sweep: sweeps[b.name] ?? b.sweep })) }),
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
  const branches = answer.status === "ready" ? shown(answer.value, snapshot) : [];

  return (
    <div className="officium-rise flex h-full min-h-0 w-full flex-col gap-4 py-6" data-testid="control-branches">
      <header className="flex flex-row flex-wrap items-center gap-x-3 gap-y-1 px-4 sm:px-6">
        <h1 className="font-[family-name:var(--font-jd-display)] text-[28px] font-bold leading-none">{copy.title}</h1>
        <Badge register="tag" tone="neutral" fill="subtle" size="xs">
          <Text>{copy.readOnly}</Text>
        </Badge>
        <Text as="p" className="basis-full text-sm text-[color:var(--jd-muted)] lg:basis-auto lg:flex-1">
          {copy.lede}
        </Text>
      </header>
      <div className="flex min-h-0 flex-1 flex-col gap-2 px-4 sm:px-6">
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
          <EmptyState title={copy.emptyTitle}>
            <span>
              {copy.emptyLead}
              <code>{copy.startCommand}</code>
              {copy.emptyJoin}
              <code>{copy.openCommand}</code>
              {copy.emptyTail}
            </span>
          </EmptyState>
        )}
        {state === "populated" && answer.status === "ready" && (
          <>
            <SnapshotSelector branches={answer.value} />
            <BranchList title={copy.openBranches} sweeps={sweeps} systemaBase={`/app/p/${projectId}/systema`} branches={branches.filter((b) => b.status === "OPEN")} />
            <BranchList title={copy.closedBranches} systemaBase={`/app/p/${projectId}/systema`} branches={branches.filter((b) => b.status !== "OPEN")} />
            <MergedHistory projectId={projectId} />
          </>
        )}
      </div>
    </div>
  );
}
