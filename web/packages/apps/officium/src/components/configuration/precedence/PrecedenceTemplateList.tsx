import { Text } from "@javadaba/ui";

import type { PrecedenceTemplate } from "../../../lib/configuration/precedence-templates";
import { useCopy } from "../../../lib/i18n/use-copy";

/** The templates a project can start from: one real button per row, with its title, one line and how many rules it adds. */
export function PrecedenceTemplateList({ templates, onPick }: { templates: PrecedenceTemplate[]; onPick: (template: PrecedenceTemplate) => void }) {
  const copy = useCopy().configuration.precedenceTemplates;
  if (templates.length === 0) return <Text className="text-sm text-[color:var(--jd-muted)]">{copy.empty}</Text>;
  return (
    <ul className="m-0 flex min-w-0 list-none flex-col gap-2 p-0" aria-label={copy.listLabel}>
      {templates.map((t) => (
        <li key={`${t.presetKey}/${t.id}`} className="flex min-w-0 flex-col">
          <button
            type="button"
            aria-label={copy.pick(t.title)}
            onClick={() => onPick(t)}
            className="flex min-h-11 min-w-0 flex-col items-start gap-1 rounded-2xl bg-[color:var(--jd-card)] px-4 py-3 text-left focus-visible:ring-2"
          >
            <Text className="min-w-0 break-words text-sm font-semibold">{t.title}</Text>
            <Text className="min-w-0 break-words text-sm text-[color:var(--jd-muted)]">{t.description}</Text>
            <Text className="text-xs text-[color:var(--jd-muted)]">{copy.ruleCount(t.rules.length)}</Text>
          </button>
        </li>
      ))}
    </ul>
  );
}
