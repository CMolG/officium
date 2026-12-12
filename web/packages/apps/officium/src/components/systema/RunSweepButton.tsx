import { useRef, useState } from "react";
import { Button, Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import { sweepButtonState, type ListStatus, type Listing, type RunResult } from "../../lib/systema/sweep-requests";

type Props = { branch: string; listing: Listing; status: ListStatus; retry: () => void; canEdit: boolean; run: (branch: string) => Promise<RunResult> };

const NETWORK: RunResult = { ok: false, error: "network", message: "" };

/**
 * Run sweep on an open branch (card://JAVA-1615): the autoloop or an agent window runs it, and the branch says which.
 * While a request waits or runs the button is off, so a second click queues nothing; with nobody online it shows the
 * command to run by hand, and a viewer is told why it is off. Until the first listing answers it says it is checking, and
 * when that read failed it says so and offers Try again: it never claims nobody is online.
 */
export function RunSweepButton({ branch, listing, status, retry, canEdit, run }: Props) {
  const copy = useCopy().systema.runSweep;
  const sending = useRef(false);
  const [refusal, setRefusal] = useState<string | null>(null);
  const state = sweepButtonState(listing.requests.find((r) => r.branch === branch), listing.availability, branch, canEdit, status);
  const off = state.kind !== "idle" && state.kind !== "done" && state.kind !== "failed";
  const click = async () => {
    if (sending.current || off) return;
    sending.current = true;
    setRefusal(null);
    const result = await run(branch).catch(() => NETWORK);
    sending.current = false;
    if (!result.ok) setRefusal(result.error === "forbidden" ? copy.forbidden : result.message || copy.refused);
  };
  return (
    <div className="flex min-w-0 flex-col items-start gap-1" data-testid="run-sweep" data-state={state.kind}>
      <Button type="button" register="ui" className="min-h-11" disabled={off} aria-busy={state.kind === "loading" || undefined} onClick={() => void click()}>
        {state.kind === "failed" ? copy.retry : copy.label}
      </Button>
      {state.kind === "loading" && (
        <Text role="status" className="text-sm text-[color:var(--jd-muted)]" data-testid="run-sweep-loading">
          {copy.loading}
        </Text>
      )}
      {state.kind === "error" && (
        <>
          <Text role="alert" className="min-w-0 break-words text-sm [overflow-wrap:anywhere]" data-testid="run-sweep-list-failed">
            {copy.listFailed}
          </Text>
          <Button type="button" register="ui" className="min-h-11" onClick={retry}>
            {copy.tryAgain}
          </Button>
        </>
      )}
      {state.kind === "done" && (
        <Text className="text-sm text-[color:var(--jd-muted)]" data-testid="run-sweep-done">
          {copy.done}
        </Text>
      )}
      {(state.kind === "queued" || state.kind === "running") && (
        <Text role="status" className="text-sm text-[color:var(--jd-muted)]" data-testid="run-sweep-status" data-runner={state.runner ?? "none"}>
          {state.kind === "queued" ? copy.queued(state.runner) : copy.running(state.runner)}
        </Text>
      )}
      {state.kind === "viewer" && (
        <Text className="min-w-0 text-sm text-[color:var(--jd-muted)]" data-testid="run-sweep-viewer">
          {copy.viewer}
        </Text>
      )}
      {state.kind === "failed" && (
        <Text role="alert" className="min-w-0 break-words text-sm [overflow-wrap:anywhere]" data-testid="run-sweep-failed">
          {copy.failed(state.reason)}
        </Text>
      )}
      {state.kind === "disabled" && (
        <Text className="min-w-0 text-sm text-[color:var(--jd-muted)]" data-testid="run-sweep-command">
          {copy.nobody}
          <code className="break-all select-all">{state.command}</code>
        </Text>
      )}
      {refusal && (
        <Text role="alert" className="min-w-0 break-words text-sm [overflow-wrap:anywhere]" data-testid="run-sweep-refusal">
          {refusal}
        </Text>
      )}
    </div>
  );
}
