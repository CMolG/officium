"use client";

import { Text } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";
import type { SubMetricRow } from "../../../lib/systema/statistics";

/** One bar per sub-metric, 0 to 100. A sub-metric nobody measured has no bar and says so, never a 0. */
export function SubMetricBars({ rows }: { rows: SubMetricRow[] }) {
  const copy = useCopy().systema.statistics;
  return (
    <section className="flex flex-col gap-2" aria-labelledby="sub-metrics-title">
      <h2 id="sub-metrics-title" className="text-sm font-semibold">
        {copy.subMetrics}
      </h2>
      <ul className="flex flex-col gap-3">
        {rows.map((m) => (
          <li key={m.id} className="flex flex-col gap-1" data-testid="sub-metric" data-measured={m.value !== null}>
            <div className="flex flex-row items-baseline gap-2">
              <Text className="text-sm font-medium">{m.id}</Text>
              {m.source && <Text className="text-xs text-[color:var(--jd-muted)]">{copy.source[m.source as keyof typeof copy.source] ?? m.source}</Text>}
              <Text className="ml-auto text-sm tabular-nums">{m.value === null ? copy.notMeasured : Math.round(m.value)}</Text>
            </div>
            <div className="h-2 w-full overflow-hidden rounded-full bg-[color:var(--jd-line)]">
              {m.value !== null && <div className="h-full bg-[color:var(--jd-accent)]" style={{ width: `${Math.max(0, Math.min(100, m.value))}%` }} />}
            </div>
            {m.evidence && (
              <Text as="p" className="text-xs text-[color:var(--jd-muted)]">
                {m.evidence}
              </Text>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
