"use client";

import { Text } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";
import type { InsightRow } from "../../../lib/systema/statistics";
import { CreateCardButton } from "./CreateCardButton";
import { InsightItem as Item } from "./InsightItem";

type Props = { projectId: string; domain: string; highlights: InsightRow[]; insights: InsightRow[] };

/** What went well, and what to do about what did not; an insight offers to become a card. */
export function HighlightsInsights({ projectId, domain, highlights, insights }: Props) {
  const copy = useCopy().systema.statistics;
  const empty = (
    <Text as="p" className="text-sm text-[color:var(--jd-muted)]">
      {copy.none}
    </Text>
  );
  return (
    <div className="flex flex-col gap-4">
      <section className="flex flex-col gap-2" aria-labelledby="highlights-title">
        <h2 id="highlights-title" className="text-sm font-semibold">
          {copy.highlights}
        </h2>
        {highlights.length === 0 && empty}
        <ul className="flex flex-col gap-2">
          {highlights.map((h) => (
            <Item key={h.id} item={h} />
          ))}
        </ul>
      </section>
      <section className="flex flex-col gap-2" aria-labelledby="insights-title">
        <h2 id="insights-title" className="text-sm font-semibold">
          {copy.insights}
        </h2>
        {insights.length === 0 && empty}
        <ul className="flex flex-col gap-2">
          {insights.map((i) => (
            <Item key={i.id} item={i}>
              <CreateCardButton projectId={projectId} domain={domain} insight={i} />
            </Item>
          ))}
        </ul>
      </section>
    </div>
  );
}
