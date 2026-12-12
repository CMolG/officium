"use client";

import { Link } from "@javadaba/ui/navigation";
import { Button, Text } from "@javadaba/ui";

import { PHASE_VERB } from "../../lib/backlog/role-config";
import { PHASES } from "../../lib/backlog/role-matrix";
import type { Project } from "../../lib/backlog/types";
import { useCopy } from "../../lib/i18n/use-copy";
import { SectionHead } from "./SheetParts";

/**
 * How a card reaches a role (JAVA-1628): the four steps the board takes, the five phases in words, and where a
 * project's own cells are changed. The first thing the Roles index says, before the list of roles.
 */
export function RoleGuide({ owned }: { owned: Project | null }) {
  const study = useCopy().study;
  return (
    <section aria-labelledby="roles-how" className="flex flex-col gap-6">
      <SectionHead id="roles-how">{study.roles.heading}</SectionHead>
      <Text as="p" className="max-w-[62ch] text-base text-[color:var(--jd-muted)]">
        {study.roles.lede}
      </Text>
      <ol className="flex flex-col gap-2 pl-0">
        {study.roles.steps.map((step, i) => (
          <li key={step} className="flex flex-row items-start gap-3">
            <Text aria-hidden="true" className="w-5 shrink-0 font-[family-name:var(--font-jd-kicker)] font-bold text-[color:var(--jd-muted)]">
              {`${i + 1}.`}
            </Text>
            <Text>{step}</Text>
          </li>
        ))}
      </ol>
      <ul className="flex flex-col border-t border-[color:var(--jd-line)]">
        {PHASES.map((phase) => (
          <li key={phase} className="flex flex-row flex-wrap items-baseline gap-x-4 gap-y-1 border-b border-[color:var(--jd-line)] py-3">
            <Text className="w-40 shrink-0 font-bold">{study.phase[phase]}</Text>
            <Text className="w-20 shrink-0 font-[family-name:var(--font-jd-kicker)] text-xs text-[color:var(--jd-muted)]">{PHASE_VERB[phase]}</Text>
            <Text className="min-w-0 flex-1 text-sm text-[color:var(--jd-muted)]">{study.roles.legend[phase]}</Text>
          </li>
        ))}
      </ul>
      <div className="flex flex-row flex-wrap items-center justify-between gap-3">
        <Text as="p" className="min-w-0 max-w-[56ch] flex-1 basis-56 text-sm text-[color:var(--jd-muted)]">
          {study.roles.defaultTable}
        </Text>
        {owned ? (
          <Button asChild register="ui" variant="outline" className="min-h-11 min-w-0 max-w-full whitespace-normal text-center">
            <Link href={`/app/configuration/p/${owned.id}/work-profile`}>
              <Text>{study.configure.link(owned.name)}</Text>
            </Link>
          </Button>
        ) : null}
      </div>
    </section>
  );
}
