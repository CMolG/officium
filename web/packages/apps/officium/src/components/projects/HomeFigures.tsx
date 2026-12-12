import type { HomeFigures as Figures } from "../../lib/backlog/home-metrics";
import type { Card } from "../../lib/backlog/types";
import { Text } from "@javadaba/ui";
import { figuresOf } from "./home-figures";

/**
 * The figures across projects (Off-Home, five of them). Only the ones with a value are drawn: "Waiting on you"
 * uses the server count, falling back to the local list only when the measurement is unavailable.
 */
export function HomeFigures({ figures, waiting, now }: { figures: Figures | null; waiting: readonly Card[]; now: number }) {
  const list = figuresOf(figures, waiting, now);
  if (list.length === 0) return null;
  return (
    <ul aria-label="Across your projects" className="m-0 flex list-none flex-row flex-wrap gap-3 p-0">
      {list.map((figure) => (
        <li key={figure.label} className="flex min-w-0 grow basis-36 flex-col gap-0.5 rounded-[var(--radius-jd-md)] bg-[color:var(--jd-card)] p-3">
          <Text size="xs" tone="muted">
            {figure.label}
          </Text>
          <span className="font-[family-name:var(--font-jd-display)] text-3xl font-bold leading-tight tracking-tight">{figure.value}</span>
          <Text size="xs" tone="muted">
            {figure.help}
          </Text>
        </li>
      ))}
    </ul>
  );
}
