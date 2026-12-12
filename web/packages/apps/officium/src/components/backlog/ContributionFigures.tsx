import { Bot, UserRound } from "lucide-react";

import { Table, Text } from "@javadaba/ui";

import type { Metrics } from "../../lib/backlog/types";
import { formatEstimate } from "../../lib/backlog/value-format";

export function ContributionFigures({ metrics }: { metrics: Metrics }) {
  // An API older than JAVA-1777 sends no cost per contributor: then there is no column (card://JAVA-1777).
  const pricedColumn = metrics.contributions.some((c) => c.usd !== undefined);

  return (
    <section>
      <h2 className="mb-2 text-xs font-bold uppercase tracking-widest text-[color:var(--jd-muted)]">Contributions</h2>
      {metrics.contributions.length === 0 ? (
        <p className="text-sm text-[color:var(--jd-muted)]">Nobody delivered or logged time in this period.</p>
      ) : (
        <Table>
          <thead>
            <tr>
              <th><Text>Who</Text></th>
              <th data-num><Text>Delivered</Text></th>
              <th data-num><Text>Hours</Text></th>
              {pricedColumn && (
                <th data-num title="Estimated at API list prices (USD)"><Text>Est. cost</Text></th>
              )}
            </tr>
          </thead>
          <tbody>
            {metrics.contributions.map((c) => (
              <tr key={c.who}>
                <td className="font-medium">
                  <span className="inline-flex flex-row items-center gap-1.5">
                    {c.kind === "agent" ? <Bot size={13} aria-hidden="true" /> : <UserRound size={13} aria-hidden="true" />}
                    {c.who}
                  </span>
                </td>
                <td data-num>{c.delivered}</td>
                <td data-num><Text>{c.hours.toFixed(2)}h</Text></td>
                {pricedColumn && (
                  <td data-num>
                    {c.usd === null || c.usd === undefined
                      ? <Text className="text-[color:var(--jd-muted)]">{c.unpricedRows ? "no price" : "—"}</Text>
                      : <Text>{formatEstimate(c.usd)}</Text>}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </Table>
      )}
    </section>
  );
}
