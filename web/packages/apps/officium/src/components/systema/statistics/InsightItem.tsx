"use client";

import { Text } from "@javadaba/ui";

import type { InsightRow } from "../../../lib/systema/statistics";

/** One highlight or insight: its title, the path it points at and the evidence it rests on. */
export function InsightItem({ item, children }: { item: InsightRow; children?: React.ReactNode }) {
  return (
    <li className="flex flex-col gap-1 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-3" data-testid="insight">
      <Text className="text-sm font-medium">{item.title}</Text>
      {item.path && (
        <Text className="text-xs text-[color:var(--jd-muted)]">
          <code>{item.path}</code>
        </Text>
      )}
      {item.evidence && (
        <Text as="p" className="text-xs text-[color:var(--jd-muted)]">
          {item.evidence}
        </Text>
      )}
      {children}
    </li>
  );
}
