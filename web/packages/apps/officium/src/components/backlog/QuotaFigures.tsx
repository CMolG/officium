import { Table, Text } from "@javadaba/ui";

import type { Metrics } from "../../lib/backlog/types";
import { quotaRows } from "../../lib/backlog/quota-figures";

/** The plan quota for the selected period, from the agents' own readings (card://JAVA-2397). */
export function QuotaFigures({ metrics, showEmpty = true }: { metrics: Metrics; showEmpty?: boolean }) {
  if (!metrics.quotaShare) return null;
  const rows = quotaRows(metrics.quotaShare);
  if (rows === null && !showEmpty) return null;
  return (
    <section className="flex min-w-0 flex-col gap-2" aria-label="Plan quota used">
      <h2 className="text-xs font-bold uppercase tracking-widest text-[color:var(--jd-muted)]">Plan quota used</h2>
      {rows === null ? (
        <Text className="text-sm text-[color:var(--jd-muted)]">No plan quota readings for this period.</Text>
      ) : (
        <>
          <Text className="text-sm text-[color:var(--jd-muted)]">
            Percentage points used in each plan window. Card shares are based on the API value of their work.
          </Text>
          <div className="overflow-x-auto">
            <Table>
              <thead>
                <tr>
                  <th><Text>What</Text></th>
                  <th data-num aria-label="5-hour window"><Text>5-hour</Text></th>
                  <th data-num aria-label="7-day window"><Text>7-day</Text></th>
                </tr>
              </thead>
              <tbody>
                {rows.map((r) => (
                  <tr key={r.label}>
                    <td><Text>{r.label}</Text></td>
                    <td data-num><Text>{r.fiveHour}</Text></td>
                    <td data-num><Text>{r.sevenDay}</Text></td>
                  </tr>
                ))}
              </tbody>
            </Table>
          </div>
        </>
      )}
    </section>
  );
}
