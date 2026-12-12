import { Button, Text } from "@javadaba/ui";

import { PrecedenceTemplatesControl } from "./PrecedenceTemplatesControl";
import type { usePrecedence } from "./use-precedence";

/** The owner's row under the rules: add a rule or start from a template on the left, the draft's count, Discard and Save on the right. */
export function PrecedenceActions({ p, onAdd, onTemplates }: { p: ReturnType<typeof usePrecedence>; onAdd: () => void; onTemplates: () => void }) {
  return (
    <div className="flex flex-row flex-wrap items-start gap-2">
      <Button type="button" register="ui" variant="outline" className="min-h-11" disabled={p.full} onClick={onAdd}>
        Add rule
      </Button>
      <PrecedenceTemplatesControl unsaved={p.changes > 0} onOpen={onTemplates} />
      {p.full && <Text className="text-sm text-[color:var(--jd-muted)]">20 of 20. Delete or merge a rule to add another.</Text>}
      <span className="ml-auto flex flex-row items-center gap-2">
        {p.changes > 0 && <Text className="text-sm text-[color:var(--jd-muted)]">{`${p.changes} ${p.changes === 1 ? "change" : "changes"}`}</Text>}
        <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={p.changes === 0 || p.saving} onClick={p.discard}>
          Discard
        </Button>
        <Button type="button" register="ui" className="min-h-11" disabled={p.changes === 0 || p.saving || p.firstProblem !== null} onClick={() => void p.save()}>
          {p.saving ? "Saving…" : "Save rules"}
        </Button>
      </span>
    </div>
  );
}
