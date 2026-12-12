"use client";

import { Text } from "@javadaba/ui";

import { DEFAULT_ROLE_MATRIX, roleLabel } from "../../lib/backlog/role-config";
import { walkOf } from "../../lib/backlog/role-eligibility";
import type { Specimen } from "../../lib/study/specimens";
import { useCopy } from "../../lib/i18n/use-copy";
import { KICKER } from "./SheetParts";

/**
 * A card's path through the board (JAVA-1628): each phase, the roles the default table hands it to, and the model
 * and effort they run with. The role a sheet is about is marked with a diamond, its name in bold and the words
 * `This role`, never by colour alone.
 */
export function StudyWalk({ specimen, marked }: { specimen: Specimen; marked: string | null }) {
  const study = useCopy().study;
  const path = walkOf(specimen, DEFAULT_ROLE_MATRIX);
  return (
    <div className="flex flex-col gap-3">
      <Text id={`walk-${specimen.key}`} className={KICKER}>
        {study.example.path}
      </Text>
      <ol aria-labelledby={`walk-${specimen.key}`} className="flex flex-col gap-3">
        {path.map((step) => {
          const own = marked ? step.runConfigs[marked] : step.runConfig;
          return (
            <li key={step.phase} className="flex flex-col gap-2 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-4">
              <div className="flex flex-row flex-wrap items-baseline justify-between gap-3">
                <Text className="font-semibold">{study.phase[step.phase]}</Text>
                {own && (
                  <Text className="font-[family-name:var(--font-jd-kicker)] text-xs text-[color:var(--jd-muted)]">{`${own.model} · ${own.effort}`}</Text>
                )}
              </div>
              <ul className="flex flex-row flex-wrap gap-2">
                {step.roles.map((role) => {
                  const isMarked = role === marked;
                  return (
                    <li
                      key={role}
                      aria-current={isMarked ? "true" : undefined}
                      className={`flex flex-row items-center gap-2 rounded-full border px-3 py-1 text-sm ${
                        isMarked ? "border-[color:var(--jd-ink)] font-bold" : "border-[color:var(--jd-line)] text-[color:var(--jd-muted)]"
                      }`}
                    >
                      {isMarked && (
                        <span aria-hidden="true" className="size-2 rotate-45 bg-[color:var(--jd-ink)]" />
                      )}
                      <Text>{roleLabel(role)}</Text>
                      {isMarked && <Text className="text-xs font-normal text-[color:var(--jd-muted)]">{study.example.marked}</Text>}
                    </li>
                  );
                })}
              </ul>
            </li>
          );
        })}
      </ol>
    </div>
  );
}
