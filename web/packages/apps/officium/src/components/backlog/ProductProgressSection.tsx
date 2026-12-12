import { Text } from "@javadaba/ui";

import type { ProductProgress } from "../../lib/backlog/metrics-types";

const number = new Intl.NumberFormat("en-US", { maximumFractionDigits: 0 });

export function ProductProgressSection({ progress: p }: { progress: ProductProgress }) {
  const product = p.features + p.improvements;
  const issues = p.defects === 0
    ? "No linked defects to date"
    : `${p.defects} ${p.defects === 1 ? "defect" : "defects"} on ${p.withRegressions} product ${p.withRegressions === 1 ? "card" : "cards"} to date`;
  const figures = [
    ["New features and stories", p.features], ["Improvements", p.improvements],
    ["Fixes", p.fixes], ["Other work", p.other],
  ] as const;
  return (
    <section aria-label="What reached Done" className="flex min-w-0 flex-col gap-3 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-4">
      <div className="flex flex-col gap-1">
        <h2 className="text-base font-semibold">What reached Done</h2>
        <Text size="sm" tone="muted">Cards still in Done, grouped by when they last entered it. Epics are excluded.</Text>
      </div>
      <dl className="flex flex-row flex-wrap gap-y-3">
        {figures.map(([label, count]) => (
          <div key={label} className="flex w-1/2 min-w-0 flex-col justify-between gap-1 pr-2 sm:w-1/4">
            <dt className="text-sm text-[color:var(--jd-muted)]"><Text>{label}</Text></dt>
            <dd className="m-0 text-2xl font-bold"><Text data-num>{number.format(count)}</Text></dd>
          </div>
        ))}
      </dl>
      {product === 0 ? (
        <Text size="sm">No product changes reached Done in this period.</Text>
      ) : (
        <div className="flex flex-col gap-2 border-t border-[color:var(--jd-line)] pt-3">
          <Text weight="semibold">{`${product} product ${product === 1 ? "card" : "cards"} · ${issues}`}</Text>
          {p.covered && p.grossTokens !== null && p.freshAndOutput !== null ? (
            <div className="flex flex-col gap-1">
              <Text size="sm"><strong>{number.format(p.grossTokens / p.covered)}</strong> tokens per recorded product card, including cache reads</Text>
              <Text size="sm" tone="muted">
                {`${number.format(p.freshAndOutput / p.covered)} excluding cache reads. Recorded sessions cover ${p.covered} of ${product} product cards across all dates.`}
              </Text>
            </div>
          ) : <Text size="sm" tone="muted">No token records for this product work.</Text>}
          <Text size="sm">{`Goals · Revenue ${p.revenue} · Visibility ${p.visibility} · Untagged ${p.unassigned}`}</Text>
          <Text size="sm" tone="muted">Use goal-revenue and goal-visibility to mark intent. Actual earnings and reach are unknown here.</Text>
        </div>
      )}
    </section>
  );
}
