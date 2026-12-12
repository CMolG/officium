"use client";

import { Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import type { MutationInfo } from "../../lib/systema/coverage-report";

/**
 * The detail of one module's mutation: the score move from the base side, the counts and every surviving mutant
 * (file:line, mutator, what it changed), the ones the base side did not have first and tagged "New".
 */
export function MutantList({ mutation }: { mutation: MutationInfo }) {
  const copy = useCopy().systema.coverage.table.mutation;
  const survivors = [...mutation.survivors].sort((a, b) => Number(b.isNew) - Number(a.isNew));
  return (
    <div className="flex flex-col gap-2 p-2" data-testid="mutant-detail">
      <Text className="block font-medium">{copy.score(mutation.baseline, mutation.score)}</Text>
      <Text className="block text-xs text-[color:var(--jd-muted)]">
        {copy.counts(mutation.killed, mutation.survived, mutation.noCoverage, mutation.timedOut)}
      </Text>
      <Text className="block text-xs font-medium">{copy.survivors}</Text>
      {survivors.length === 0 && <Text className="block text-xs text-[color:var(--jd-muted)]">{copy.none}</Text>}
      <ul className="flex flex-col gap-1">
        {survivors.map((s) => (
          <li key={s.id} data-testid="mutant" data-new={String(s.isNew)} className="flex min-w-0 flex-row flex-wrap items-baseline gap-2 text-xs">
            <Text className="min-w-0 break-all font-medium">{`${s.file}:${s.line}`}</Text>
            <Text className="text-[color:var(--jd-muted)]">{s.mutator}</Text>
            <Text className="min-w-0 flex-1 break-all">{s.desc}</Text>
            {s.isNew && <Text className="rounded border border-[color:var(--jd-line)] px-1 font-medium">{copy.newTag}</Text>}
          </li>
        ))}
      </ul>
      {mutation.truncated > 0 && <Text className="block text-xs text-[color:var(--jd-muted)]">{copy.more(mutation.truncated)}</Text>}
    </div>
  );
}
