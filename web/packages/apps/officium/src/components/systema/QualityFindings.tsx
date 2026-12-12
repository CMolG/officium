"use client";

import { Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import type { QualityFinding } from "../../lib/systema/coverage-report";

/** The duplicated blocks (both places) and complex functions of one module, each with its minutes of debt. */
export function QualityFindings({ findings }: { findings: QualityFinding[] }) {
  const copy = useCopy().systema.coverage.table.quality;
  const blocks = findings.filter((f) => f.kind === "duplicated-block");
  const functions = findings.filter((f) => f.kind === "complex-function");
  return (
    <div className="flex flex-col gap-2 p-2" data-testid="quality-detail">
      <Text className="block text-xs font-medium">{copy.duplicated}</Text>
      {blocks.length === 0 && <Text className="block text-xs text-[color:var(--jd-muted)]">{copy.none}</Text>}
      <ul className="flex flex-col gap-1">
        {blocks.map((f) => (
          <li key={f.id} data-testid="duplicated-block" className="flex min-w-0 flex-row flex-wrap items-baseline gap-2 text-xs">
            <Text className="min-w-0 flex-1 break-all">{copy.block(f.file, f.start, f.end, f.other?.file ?? "", f.other?.start ?? 0, f.other?.end ?? 0)}</Text>
            <Text className="text-[color:var(--jd-muted)]">{copy.minutes(f.debtMinutes)}</Text>
          </li>
        ))}
      </ul>
      <Text className="block text-xs font-medium">{copy.complex}</Text>
      {functions.length === 0 && <Text className="block text-xs text-[color:var(--jd-muted)]">{copy.none}</Text>}
      <ul className="flex flex-col gap-1">
        {functions.map((f) => (
          <li key={f.id} data-testid="complex-function" className="flex min-w-0 flex-row flex-wrap items-baseline gap-2 text-xs">
            <Text className="min-w-0 flex-1 break-all">{copy.fn(f.fn, f.file, f.line, f.score, f.threshold)}</Text>
            <Text className="text-[color:var(--jd-muted)]">{copy.minutes(f.debtMinutes)}</Text>
          </li>
        ))}
      </ul>
    </div>
  );
}
