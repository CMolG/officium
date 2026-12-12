import { Button, Input, Label } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";
import type { TermRow } from "./use-glossary";

/** One term: the name to use, the words it replaces and a note (inputs for an owner), and its remove control. */
export function GlossaryRow({ n, row, editable, onChange, onRemove }: { n: number; row: TermRow; editable: boolean; onChange: (next: TermRow) => void; onRemove: () => void }) {
  const t = useCopy().configuration.glossary;
  const field = (key: "canonical" | "instead" | "note", label: string, className?: string) => (
    <div className={`flex min-w-0 flex-col gap-1 ${className ?? ""}`}>
      <Label htmlFor={`term-${n}-${key}`} className="text-xs">
        {label}
      </Label>
      <Input id={`term-${n}-${key}`} value={row[key]} disabled={!editable} onChange={(e) => onChange({ ...row, [key]: e.target.value })} />
    </div>
  );
  return (
    <li className="flex flex-col gap-3 rounded-2xl bg-[color:var(--jd-card)] p-4" data-testid="glossary-term-row">
      <div className="flex flex-col gap-3 sm:flex-row">
        {field("canonical", t.termLabel, "sm:w-56")}
        {field("instead", t.insteadLabel, "sm:flex-1")}
      </div>
      {field("note", t.noteLabel)}
      {editable && (
        <div className="flex flex-row justify-end">
          <Button type="button" register="ui" variant="ghost" className="min-h-11" onClick={onRemove} aria-label={`${t.remove}: ${row.canonical || n + 1}`}>
            {t.remove}
          </Button>
        </div>
      )}
    </li>
  );
}
