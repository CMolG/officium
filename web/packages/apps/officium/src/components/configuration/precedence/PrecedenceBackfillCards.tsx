import { Text } from "@javadaba/ui";

import type { BackfillPreview } from "../../../lib/configuration/precedence-backfill";

/** The cards a rule would bring in, as text: key, title, status and where each sits now. */
export function PrecedenceBackfillCards({ preview, where, label }: { preview: BackfillPreview; where: (sprint: string | null) => string; label: string }) {
  return (
    <ul className="m-0 flex max-h-72 list-none flex-col gap-2 overflow-y-auto p-0" aria-label={label}>
      {preview.cards.map((card) => (
        <li key={card.key} className="flex min-w-0 flex-col gap-0.5 rounded-xl bg-[color:var(--jd-card)] px-3 py-2">
          <Text className="min-w-0 break-words text-sm">
            <strong>{card.key}</strong> {card.title}
          </Text>
          <Text className="text-xs text-[color:var(--jd-muted)]">{`${card.status} · ${where(card.sprint)}`}</Text>
        </li>
      ))}
    </ul>
  );
}
