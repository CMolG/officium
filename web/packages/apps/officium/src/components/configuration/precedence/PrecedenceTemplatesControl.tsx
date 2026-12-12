import { Button, Text } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";

/**
 * "Start from a template" (JAVA-2003): it adds to the SAVED list, so while the page holds unsaved changes it stays,
 * disabled, with the reason in text. The dialog is mounted by the page, which keeps it open while the list swaps.
 */
export function PrecedenceTemplatesControl({ unsaved, onOpen }: { unsaved: boolean; onOpen: () => void }) {
  const copy = useCopy().configuration.precedenceTemplates;
  return (
    <div className="flex min-w-0 flex-col items-start gap-1">
      <Button type="button" register="ui" variant="outline" className="min-h-11" disabled={unsaved} onClick={onOpen}>
        {copy.control}
      </Button>
      {unsaved && <Text className="text-xs text-[color:var(--jd-muted)]">{copy.unsavedReason}</Text>}
    </div>
  );
}
