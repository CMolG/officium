import { useId, useState } from "react";
import { Button, Input, Note, Text } from "@javadaba/ui";
import type { AwayStatus, AwaySummary } from "../../lib/backlog/away";
import { formatDate, todayISO } from "../../lib/backlog/format";

interface Props {
  status: AwayStatus;
  summary: AwaySummary | null;
  saving: boolean;
  onSet: (until: string) => void;
  onClear: () => void;
  onDismissSummary: () => void;
}

/** The away controls and the return note from Off-Home 9.04. */
export function AwayPanel({ status, summary, saving, onSet, onClear, onDismissSummary }: Props) {
  const dateId = useId();
  const [until, setUntil] = useState("");
  const tomorrow = new Date(Date.parse(todayISO()) + 86_400_000).toISOString().slice(0, 10);
  const action = status.until ? "I'm back" : "Set away";
  const pendingAction = status.until ? "Ending away status…" : "Setting away status…";

  return (
    <div className="flex flex-col gap-3">
      {summary && (
        <Note tone="neutral">
          <div className="flex flex-col items-start gap-2">
            <Text className="font-bold">While you were away</Text>
            <Text>
              Agents finished {summary.deliveredByAgents} {summary.deliveredByAgents === 1 ? "card" : "cards"}.
              {" "}{summary.waitingForReview} waiting for review. {summary.waitingOnYou} waiting for an answer.
            </Text>
            <Button className="min-h-11" onClick={onDismissSummary}>Got it</Button>
          </div>
        </Note>
      )}
      <form
        className={status.until ? "flex flex-row flex-wrap items-center gap-3" : "flex flex-row flex-wrap items-end gap-3"}
        onSubmit={(event) => {
          event.preventDefault();
          if (saving) return;
          if (status.until) onClear();
          else onSet(until);
        }}
      >
        {status.until ? (
          <Text role="status">You are away until {formatDate(status.until)}. Agents keep working.</Text>
        ) : (
          <label htmlFor={dateId} className="flex min-w-0 flex-col gap-1">
            <Text>Away until</Text>
            <Input id={dateId} className="min-h-11" type="date" min={tomorrow} required value={until} onChange={(e) => setUntil(e.target.value)} />
          </label>
        )}
        {/* Keeping this button mounted and focusable preserves the user's place during the save. */}
        <Button className="min-h-11" type="submit" aria-disabled={saving}>
          <Text>{saving ? pendingAction : action}</Text>
        </Button>
      </form>
    </div>
  );
}
