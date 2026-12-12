"use client";

import { Table, Text } from "@javadaba/ui";

import { formatMetricsPeriod } from "../../lib/backlog/format";
import type { Metrics } from "../../lib/backlog/types";

/** No delivery and no hours: nothing was measured, which is different from "measured, and it was
 *  zero" -- a comparison shows this as empty, never as a false delta (JAVA-56 acceptance
 *  criterion). */
export function hasData(m: Metrics): boolean {
  const p = m.productProgress;
  if (p && p.features + p.improvements + p.fixes + p.other > 0) return true;
  return m.delivered > 0 || m.hours.total > 0 || m.contributions.length > 0 || (m.rejected?.total ?? 0) > 0 || (m.reviewReturns?.total ?? 0) > 0;
}

function tokensPerProduct(p: Metrics["productProgress"]): number | null {
  if (!p || p.grossTokens === null || !p.covered || p.covered !== p.features + p.improvements) return null;
  return Math.round(p.grossTokens / p.covered);
}

/** Side by side, with a signed delta -- text AND sign, never color alone (`interface-psychology.md`
 *  #4). A period with no data shows as empty, not folded into a false "-N" delta (JAVA-56). */
export function MetricsComparison({ a, b }: { a: Metrics; b: Metrics }) {
  const aHas = hasData(a);
  const bHas = hasData(b);
  const rows: { label: string; a: number | null; b: number | null; unit?: string }[] = [
    { label: "Delivered", a: aHas ? a.delivered : null, b: bHas ? b.delivered : null },
    { label: "Rejected", a: aHas ? (a.rejected?.total ?? 0) : null, b: bHas ? (b.rejected?.total ?? 0) : null },
    { label: "Sent back", a: aHas ? (a.reviewReturns?.total ?? 0) : null, b: bHas ? (b.reviewReturns?.total ?? 0) : null },
    { label: "Hours total", a: aHas ? a.hours.total : null, b: bHas ? b.hours.total : null, unit: "h" },
    { label: "Manual hours", a: aHas ? a.hours.manual : null, b: bHas ? b.hours.manual : null, unit: "h" },
    { label: "Agent hours", a: aHas ? a.hours.imputed : null, b: bHas ? b.hours.imputed : null, unit: "h" },
  ];
  const left = aHas ? a.productProgress : undefined;
  const right = bHas ? b.productProgress : undefined;
  if (left || right) {
    rows.unshift(
      { label: "Product cards completed", a: left ? left.features + left.improvements : null, b: right ? right.features + right.improvements : null },
      { label: "Tokens per product card", a: tokensPerProduct(left), b: tokensPerProduct(right) },
      { label: "Fixes completed", a: left?.fixes ?? null, b: right?.fixes ?? null },
      { label: "Product cards with defects", a: left?.withRegressions ?? null, b: right?.withRegressions ?? null },
    );
  }
  return (
    <div className="flex min-w-0 flex-col gap-2">
      <div className="flex flex-row flex-wrap gap-x-4 gap-y-1 text-sm text-[color:var(--jd-muted)]">
        <Text>{`Period A: ${formatMetricsPeriod(a.period)}`}</Text>
        <Text>{`Period B: ${formatMetricsPeriod(b.period)}`}</Text>
      </div>
      {(left || right) && (
        <Text size="sm" tone="muted">
          Product cards include features, stories and improvements in Done. Token averages include cache reads and only appear when every product card has records.
        </Text>
      )}
      <div className="overflow-x-auto">
      <Table>
        <thead>
          <tr>
            <th><Text>Metric</Text></th>
            <th data-num><Text>A</Text></th>
            <th data-num><Text>B</Text></th>
            <th data-num><Text>Δ (B − A)</Text></th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => {
            const empty = row.a === null || row.b === null;
            const delta = empty ? null : row.b! - row.a!;
            const sign = delta !== null && delta > 0 ? "+" : "";
            return (
              <tr key={row.label}>
                <td className="font-medium">{row.label}</td>
                <td data-num>{row.a === null ? "No data" : `${row.a.toFixed(row.unit ? 1 : 0)}${row.unit ?? ""}`}</td>
                <td data-num>{row.b === null ? "No data" : `${row.b.toFixed(row.unit ? 1 : 0)}${row.unit ?? ""}`}</td>
                <td className="font-semibold">
                  {delta === null ? "—" : `${sign}${delta.toFixed(row.unit ? 1 : 0)}${row.unit ?? ""}`}
                </td>
              </tr>
            );
          })}
        </tbody>
      </Table>
      </div>
    </div>
  );
}
