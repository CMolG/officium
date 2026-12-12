"use client";

import { Button, Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, Note, Text } from "@javadaba/ui";

import { useReturnFocus } from "../../../lib/backlog/use-return-focus";
import { useCopy } from "../../../lib/i18n/use-copy";
import { PrecedenceBackfillCards } from "./PrecedenceBackfillCards";
import { usePrecedenceBackfill } from "./use-precedence-backfill";

/** Bring a saved `join` rule's open cards into the active sprint: preview, then one confirming button (JAVA-1819). */
export function PrecedenceBackfillDialog({ projectId, ruleId, ruleName, onClose }: { projectId: string; ruleId: string; ruleName: string; onClose: () => void }) {
  const copy = useCopy().configuration.precedenceBackfill;
  const returnFocus = useReturnFocus();
  const b = usePrecedenceBackfill(projectId, ruleId);
  const { preview } = b;
  const busy = b.phase === "applying";

  return (
    <Dialog open onOpenChange={(open) => !open && !busy && onClose()}>
      <DialogContent {...returnFocus} className="max-w-lg">
        <DialogHeader>
          <DialogTitle>{copy.title(ruleName)}</DialogTitle>
          <DialogDescription>{copy.description}</DialogDescription>
        </DialogHeader>
        <div className="flex min-w-0 flex-col gap-3" aria-live="polite">
          {b.phase === "loading" && <Text className="text-sm text-[color:var(--jd-muted)]">{copy.loading}</Text>}
          {b.conflict && (
            <Note tone="warning">
              <strong>{copy.conflict.lead}</strong> {copy.conflict.body}
            </Note>
          )}
          {b.phase === "error" && (
            <Note tone="danger">
              <strong>{copy.loadFailed}</strong> {b.error} {copy.loadFailedHelp}
            </Note>
          )}
          {b.phase === "noSprint" && (
            <Note tone="warning">
              <strong>{copy.noSprint.lead}</strong> {copy.noSprint.body}
            </Note>
          )}
          {b.error && b.phase === "ready" && (
            <Note tone="danger">
              <strong>{copy.applyFailed}</strong> {b.error}
            </Note>
          )}
          {preview && (b.phase === "ready" || busy) && preview.count === 0 && <Text className="text-sm">{copy.zero(preview.sprint.name)}</Text>}
          {preview && (b.phase === "ready" || busy) && preview.count > 0 && (
            <>
              <Text className="text-sm font-medium">{copy.summary(preview.count, preview.sprint.name)}</Text>
              <PrecedenceBackfillCards preview={preview} where={copy.where} label={copy.cardsLabel} />
            </>
          )}
          {b.phase === "applied" && b.applied && (
            <Note tone="success" role="status">
              <strong>{copy.moved(b.applied.moved.length, b.applied.sprint.name)}</strong> {b.applied.moved.join(", ")}
            </Note>
          )}
        </div>
        <DialogFooter>
          {b.phase === "error" && (
            <Button type="button" register="ui" className="min-h-11" onClick={b.retry}>
              {copy.retry}
            </Button>
          )}
          {b.phase !== "applied" && b.phase !== "error" && (
            <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={busy} onClick={onClose}>
              {copy.cancel}
            </Button>
          )}
          {(b.phase === "ready" || busy) && preview && preview.count > 0 && (
            <Button type="button" register="ui" className="min-h-11" disabled={busy} onClick={() => void b.apply()}>
              {busy ? copy.working : copy.confirm(preview.count, preview.sprint.name)}
            </Button>
          )}
          {(b.phase === "applied" || b.phase === "error" || b.phase === "noSprint" || (b.phase === "ready" && preview?.count === 0)) && (
            <Button type="button" register="ui" variant="ghost" className="min-h-11" onClick={onClose}>
              {copy.close}
            </Button>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
