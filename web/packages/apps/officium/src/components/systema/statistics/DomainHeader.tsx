"use client";

import { Badge, Text } from "@javadaba/ui";

import { useCopy } from "../../../lib/i18n/use-copy";

/** The title of one domain's page, with the snapshot it read and, once measured, the score. */
export function DomainHeader({ domain, snapshotId, score }: { domain: string; snapshotId: string | null; score: number | null }) {
  const copy = useCopy().systema.statistics;
  return (
    <header className="flex flex-row flex-wrap items-center gap-x-3 gap-y-1 px-4 sm:px-6">
      <h1 className="font-[family-name:var(--font-jd-display)] text-[28px] font-bold leading-none">{copy.title(domain)}</h1>
      <Badge register="tag" tone="neutral" fill="subtle" size="xs">
        <Text>{copy.readOnly}</Text>
      </Badge>
      {score !== null && (
        <Text className="font-[family-name:var(--font-jd-display)] text-[28px] font-bold leading-none" data-testid="domain-score" aria-label={copy.score}>
          {score}
        </Text>
      )}
      <Text as="p" className="basis-full text-sm text-[color:var(--jd-muted)] lg:basis-auto lg:flex-1">
        {snapshotId ? copy.snapshot(snapshotId) : copy.lede}
      </Text>
    </header>
  );
}
