import { Table, Text } from "@javadaba/ui";
import type { Leaving } from "../../lib/backlog/away";
import { formatDate } from "../../lib/backlog/format";

export function LeavingNext({ items }: { items: readonly Leaving[] }) {
  return (
    <section aria-labelledby="home-leaving-heading" className="flex min-w-0 flex-col gap-2">
      <h2 id="home-leaving-heading" className="text-sm font-bold">Leaving next</h2>
      {items.length === 0 ? (
        <Text className="text-[color:var(--jd-muted)]">No upcoming sprint end dates.</Text>
      ) : (
        <Table aria-labelledby="home-leaving-heading" className="[&_td]:break-words max-sm:[&_td]:px-2 max-sm:[&_th]:px-2">
          <thead>
            <tr>
              <th scope="col"><Text>When</Text></th>
              <th scope="col"><Text>What</Text></th>
              <th scope="col"><Text>Room</Text></th>
              <th scope="col"><Text>State</Text></th>
            </tr>
          </thead>
          <tbody>
            {items.map((item) => (
              <tr key={item.sprintId}>
                <td><Text>{formatDate(item.date)}</Text></td>
                <td><Text>{item.title} ends</Text></td>
                <td><Text>{item.projectName}</Text></td>
                <td><Text>{item.state === "active" ? "Active" : "Planned"}</Text></td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
    </section>
  );
}
