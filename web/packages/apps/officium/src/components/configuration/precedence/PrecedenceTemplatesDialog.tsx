"use client";

import { Button, Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, Note, Text } from "@javadaba/ui";

import { useReturnFocus } from "../../../lib/backlog/use-return-focus";
import { MAX_PRECEDENCE_RULES, type PrecedenceList } from "../../../lib/configuration/precedence";
import { useCopy } from "../../../lib/i18n/use-copy";
import { PrecedenceTemplateForm } from "./PrecedenceTemplateForm";
import { PrecedenceTemplateList } from "./PrecedenceTemplateList";
import { usePrecedenceTemplates } from "./use-precedence-templates";

/** Start from a template (JAVA-2003): pick one, fill what it asks, see what each rule catches, add its rules to the saved list. */
export function PrecedenceTemplatesDialog({
  projectId,
  version,
  savedCount,
  isOwner,
  onAdded,
  onClose,
}: {
  projectId: string;
  version: number;
  savedCount: number;
  isOwner: boolean;
  onAdded: (list: PrecedenceList) => void;
  onClose: () => void;
}) {
  const copy = useCopy().configuration.precedenceTemplates;
  const returnFocus = useReturnFocus();
  const t = usePrecedenceTemplates(projectId, version, savedCount, onAdded);
  const busy = t.phase === "adding";
  const chosen = t.chosen;
  const over = chosen !== null && savedCount + chosen.rules.length > MAX_PRECEDENCE_RULES;
  const unfilled = chosen !== null && chosen.placeholders.some((p) => !t.values[p.key]?.trim());
  const reason = over ? copy.limitReason(savedCount, chosen.rules.length) : unfilled ? copy.fillReason : t.refused || t.refusal !== null ? copy.refusedReason : null;
  const form = chosen !== null && (t.phase === "filling" || busy);

  return (
    <Dialog open onOpenChange={(open) => !open && !busy && onClose()}>
      <DialogContent {...returnFocus} className="max-w-lg max-sm:h-full max-sm:max-w-full max-sm:overflow-y-auto max-sm:rounded-none">
        <DialogHeader>
          <DialogTitle>{chosen ? chosen.title : copy.title}</DialogTitle>
          <DialogDescription>{chosen ? chosen.description : copy.description}</DialogDescription>
        </DialogHeader>
        <div className="flex min-w-0 flex-col gap-3" aria-live="polite">
          {t.phase === "loading" && <Text className="text-sm text-[color:var(--jd-muted)]">{copy.loading}</Text>}
          {t.gone && (
            <Note tone="warning">
              <strong>{copy.gone.lead}</strong> {copy.gone.body}
            </Note>
          )}
          {t.phase === "error" && (
            <Note tone="danger">
              <strong>{copy.loadFailed}</strong> {t.error} {copy.loadFailedHelp}
            </Note>
          )}
          {t.phase === "list" && <PrecedenceTemplateList templates={t.templates} onPick={t.choose} />}
          {form && chosen && (
            <PrecedenceTemplateForm template={chosen} values={t.values} previews={t.previews} refusal={t.refusal} isOwner={isOwner} onChange={t.setValue} />
          )}
          {t.conflict && (
            <Note tone="warning">
              <strong>{copy.conflict.lead}</strong> {copy.conflict.body}
            </Note>
          )}
          {t.refusal?.kind === "limit" && (
            <Note tone="danger">
              <strong>{copy.limit.lead}</strong> {t.refusal.message}
            </Note>
          )}
          {t.refusal?.kind === "general" && (
            <Note tone="danger">
              <strong>{copy.addFailed}</strong> {t.refusal.message}
            </Note>
          )}
          {(t.refusal?.kind === "forbidden" || (!isOwner && form)) && (
            <Note tone="neutral">
              <strong>{copy.readOnly.lead}</strong> {copy.readOnly.body}
            </Note>
          )}
          {t.phase === "added" && (
            <Note tone="success" role="status">
              <strong>{copy.added(t.added)}</strong>
            </Note>
          )}
          {isOwner && form && reason && <Text id="tpl-reason" className="text-xs text-[color:var(--jd-muted)]">{reason}</Text>}
        </div>
        <DialogFooter>
          {t.phase === "error" && (
            <Button type="button" register="ui" className="min-h-11" onClick={t.retry}>
              {copy.retry}
            </Button>
          )}
          {form && (
            <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={busy} onClick={t.back}>
              {copy.back}
            </Button>
          )}
          {isOwner && form && (
            <Button type="button" register="ui" className="min-h-11" disabled={busy || reason !== null} aria-describedby={reason ? "tpl-reason" : undefined} onClick={() => void t.add()}>
              {busy ? copy.adding : copy.add}
            </Button>
          )}
          {(t.phase === "list" || t.phase === "added" || t.phase === "error" || t.phase === "loading") && (
            <Button type="button" register="ui" variant="ghost" className="min-h-11" onClick={onClose}>
              {t.phase === "added" ? copy.close : copy.cancel}
            </Button>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
