"use client";

import { CircleAlert, CircleCheck, CircleHelp } from "lucide-react";
import { Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import type { Gate } from "../../lib/systema/verdicts";

const ICON = { PASSED: CircleCheck, FAILED: CircleAlert, NOT_MEASURED: CircleHelp } as const;
const TONE = { PASSED: "var(--jd-ok)", FAILED: "var(--jd-bad)", NOT_MEASURED: "var(--jd-muted)" } as const;
const BACKGROUND = { PASSED: "var(--jd-ok-bg)", FAILED: "var(--jd-bad-bg)", NOT_MEASURED: "transparent" } as const;

/** The advisory gate: the word and an icon say the verdict, never color alone; a failing condition names its module and points. */
export function GateCard({ gate }: { gate: Gate | null }) {
  const copy = useCopy().systema.coverage;
  const verdict = gate?.verdict ?? "NOT_MEASURED";
  const Icon = ICON[verdict];
  return (
    <section
      aria-label={copy.gate.title}
      data-testid="gate"
      data-verdict={verdict}
      className="flex min-w-0 flex-col gap-2 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-3"
      style={{ background: BACKGROUND[verdict] }}
    >
      <div className="flex flex-row flex-wrap items-center gap-2">
        <Icon size={18} aria-hidden="true" color={TONE[verdict]} />
        <Text as="h2" className="text-sm font-bold">
          {copy.gate.title}
        </Text>
        <Text className="text-sm font-black" data-testid="gate-verdict">
          {copy.gate[verdict]}
        </Text>
        <Text className="text-xs text-[color:var(--jd-muted)]">{copy.gate.advisory}</Text>
      </div>
      {!gate && <Text className="text-sm text-[color:var(--jd-muted)]">{copy.gate.none}</Text>}
      {gate && (
        <ul className="flex min-w-0 flex-col gap-1">
          {gate.conditions.map((c) => (
            <li key={c.name} data-testid="gate-condition" data-passed={c.measured ? String(c.passed) : "not-measured"} className="flex min-w-0 flex-row flex-wrap gap-x-2 text-sm">
              <Text className="font-semibold">{copy.conditions[c.name as keyof typeof copy.conditions] ?? c.name}</Text>
              <Text>{c.measured ? (c.passed ? copy.conditionState.passed : copy.conditionState.failed) : copy.conditionState.notMeasured}</Text>
              <Text className="min-w-0 text-[color:var(--jd-muted)]">{c.detail}</Text>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
