"use client";

import type { ReactNode } from "react";
import { Text } from "@javadaba/ui";

import type { Specimen } from "../../lib/study/specimens";
import { useCopy } from "../../lib/i18n/use-copy";
import { KICKER, SectionHead } from "./SheetParts";
import { StudyWalk } from "./StudyWalk";

/**
 * The worked example a sheet shows (JAVA-1628): one real card of Officium's own board, quoted by key and title
 * (the board is private, so a viewer cannot open it), with the two sentences written for this page and its path.
 */
export function StudyExample({ id, specimen, marked, lead }: { id: string; specimen: Specimen; marked: string | null; lead?: ReactNode }) {
  const study = useCopy().study;
  const text = study.specimens[specimen.key as keyof typeof study.specimens];
  return (
    <section aria-labelledby={id} className="flex flex-col gap-5">
      <SectionHead id={id}>{study.example.heading}</SectionHead>
      <article className="flex flex-col gap-5 rounded-[var(--radius-jd-xl)] border border-[color:var(--jd-line)] p-6">
        {lead}
        <div className="flex flex-col gap-2">
          <Text className={KICKER}>{study.example.source}</Text>
          <Text className="font-semibold">{`${specimen.key} · ${specimen.title}`}</Text>
        </div>
        <div className="flex flex-col gap-4 sm:flex-row sm:gap-8">
          <div className="flex min-w-0 flex-1 flex-col gap-1">
            <Text className={KICKER}>{study.example.asked}</Text>
            <Text as="p" className="text-[color:var(--jd-muted)]">{text.asked}</Text>
          </div>
          <div className="flex min-w-0 flex-1 flex-col gap-1">
            <Text className={KICKER}>{study.example.went}</Text>
            <Text as="p" className="text-[color:var(--jd-muted)]">{text.went}</Text>
          </div>
        </div>
        <StudyWalk specimen={specimen} marked={marked} />
      </article>
    </section>
  );
}
