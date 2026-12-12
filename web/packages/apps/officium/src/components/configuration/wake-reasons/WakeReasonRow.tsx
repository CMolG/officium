import { Button, Input, Label, Text } from "@javadaba/ui";

import type { WakeReasonDraft } from "../../../lib/configuration/wake-reasons";
import { useCopy } from "../../../lib/i18n/use-copy";

/** One wake reason: its id, name and hint (inputs for an owner), how many open cards name it, and its order controls. */
export function WakeReasonRow({
  n,
  reason,
  openCards,
  editable,
  first,
  last,
  onChange,
  onMove,
  onRemove,
}: {
  n: number;
  reason: WakeReasonDraft;
  openCards: number;
  editable: boolean;
  first: boolean;
  last: boolean;
  onChange: (next: WakeReasonDraft) => void;
  onMove: (by: -1 | 1) => void;
  onRemove: () => void;
}) {
  const t = useCopy().configuration.wakeReasons;
  const who = reason.name || reason.id;
  const field = (key: "id" | "name" | "hint", label: string, className?: string) => (
    <div className={`flex min-w-0 flex-col gap-1 ${className ?? ""}`}>
      <Label htmlFor={`wake-${n}-${key}`} className="text-xs">
        {label}
      </Label>
      <Input id={`wake-${n}-${key}`} value={reason[key] ?? ""} disabled={!editable} onChange={(e) => onChange({ ...reason, [key]: e.target.value })} />
    </div>
  );
  return (
    <li className="flex flex-col gap-3 rounded-2xl bg-[color:var(--jd-card)] p-4" data-testid="wake-reason-row">
      <div className="flex flex-col gap-3 sm:flex-row">
        {field("id", t.idLabel, "sm:w-40")}
        {field("name", t.nameLabel, "sm:flex-1")}
      </div>
      {field("hint", t.hintLabel)}
      <div className="flex flex-row flex-wrap items-center justify-between gap-2">
        <Text className="text-sm text-[color:var(--jd-muted)]">{t.openCards(openCards)}</Text>
        {editable && (
          <div className="flex flex-row flex-wrap gap-2">
            <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={first} onClick={() => onMove(-1)} aria-label={`${t.moveUp}: ${who}`}>
              {t.moveUp}
            </Button>
            <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={last} onClick={() => onMove(1)} aria-label={`${t.moveDown}: ${who}`}>
              {t.moveDown}
            </Button>
            <Button type="button" register="ui" variant="ghost" className="min-h-11" onClick={onRemove} aria-label={`${t.remove}: ${who}`}>
              {t.remove}
            </Button>
          </div>
        )}
      </div>
    </li>
  );
}
