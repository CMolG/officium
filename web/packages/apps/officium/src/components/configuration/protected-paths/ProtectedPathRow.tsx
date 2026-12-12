import { Button, Input, Label } from "@javadaba/ui";

import type { ProtectedPathDraft } from "../../../lib/configuration/protected-paths";
import { useCopy } from "../../../lib/i18n/use-copy";

/** One protected path: its glob and the reason a person will read when a change is held (inputs for an owner). */
export function ProtectedPathRow({
  n,
  entry,
  editable,
  onChange,
  onRemove,
}: {
  n: number;
  entry: ProtectedPathDraft;
  editable: boolean;
  onChange: (next: ProtectedPathDraft) => void;
  onRemove: () => void;
}) {
  const t = useCopy().configuration.protectedPaths;
  const field = (key: "glob" | "reason", label: string, className: string) => (
    <div className={`flex min-w-0 flex-col gap-1 ${className}`}>
      <Label htmlFor={`protected-${n}-${key}`} className="text-xs">
        {label}
      </Label>
      <Input id={`protected-${n}-${key}`} value={entry[key]} disabled={!editable} onChange={(e) => onChange({ ...entry, [key]: e.target.value })} />
    </div>
  );
  return (
    <li className="flex flex-col gap-3 rounded-2xl bg-[color:var(--jd-card)] p-4" data-testid="protected-path-row">
      <div className="flex flex-col gap-3 sm:flex-row">
        {field("glob", t.globLabel, "sm:w-64")}
        {field("reason", t.reasonLabel, "sm:flex-1")}
      </div>
      {editable && (
        <div className="flex flex-row">
          <Button type="button" register="ui" variant="ghost" className="min-h-11" onClick={onRemove} aria-label={`${t.remove}: ${entry.glob || n + 1}`}>
            {t.remove}
          </Button>
        </div>
      )}
    </li>
  );
}
