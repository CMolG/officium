"use client";

import { useState } from "react";
import { Button, Text } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";
import { PrecedenceBackfillDialog } from "./PrecedenceBackfillDialog";
import type { DraftRule } from "./use-precedence";

/**
 * The owner's one text control on a saved `join` rule's row (JAVA-1819). It acts on the saved rule, so while the page holds
 * unsaved changes it stays, disabled, with the reason in text. A rule that does not join, or is not saved, has none.
 */
export function PrecedenceBackfillControl({ projectId, draft, unsaved }: { projectId: string; draft: DraftRule; unsaved: boolean }) {
  const copy = useCopy().configuration.precedenceBackfill;
  const [open, setOpen] = useState(false);
  const { rule } = draft;
  if (rule.id === null || rule.defaults.sprint !== "join") return null;
  return (
    <div className="flex basis-full flex-col items-start gap-1 pl-8">
      <Button type="button" register="ui" variant="ghost" className="min-h-11 px-2" disabled={unsaved} onClick={() => setOpen(true)}>
        {copy.control}
      </Button>
      {unsaved && <Text className="text-xs text-[color:var(--jd-muted)]">{copy.unsavedReason}</Text>}
      {open && <PrecedenceBackfillDialog projectId={projectId} ruleId={rule.id} ruleName={rule.name} onClose={() => setOpen(false)} />}
    </div>
  );
}
