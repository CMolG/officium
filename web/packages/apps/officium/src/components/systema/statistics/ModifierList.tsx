"use client";

import { Text } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";
import type { ModifierRow } from "../../../lib/systema/statistics";

/** The modifiers that moved the score, each with the points the registry priced it at. */
export function ModifierList({ rows }: { rows: ModifierRow[] }) {
  const copy = useCopy().systema.statistics;
  return (
    <section className="flex flex-col gap-2" aria-labelledby="modifiers-title">
      <h2 id="modifiers-title" className="text-sm font-semibold">
        {copy.modifiers}
      </h2>
      {rows.length === 0 && (
        <Text as="p" className="text-sm text-[color:var(--jd-muted)]">
          {copy.noModifiers}
        </Text>
      )}
      <ul className="flex flex-col gap-1">
        {rows.map((m) => (
          <li key={m.id} className="flex flex-row items-baseline gap-2" data-testid="modifier">
            <Text className="text-sm">{copy.modifier[m.id as keyof typeof copy.modifier] ?? m.id}</Text>
            <Text className={`ml-auto text-sm tabular-nums ${m.flat < 0 ? "text-[color:var(--jd-bad)]" : "text-[color:var(--jd-ok)]"}`}>{copy.points(m.flat)}</Text>
          </li>
        ))}
      </ul>
    </section>
  );
}
