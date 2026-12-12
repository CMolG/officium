"use client";

import { Link } from "@javadaba/ui/navigation";
import { Text } from "@javadaba/ui";

import { CATEGORY_CONFIG, CATEGORY_GROUPS, categoryColor, categorySheetHref } from "../../lib/backlog/category-config";
import { DEFAULT_ROLE_MATRIX, PHASE_STATUS } from "../../lib/backlog/role-config";
import { PHASES } from "../../lib/backlog/role-matrix";
import type { Category } from "../../lib/backlog/types";
import { useCopy } from "../../lib/i18n/use-copy";
import precedence from "../../lib/backlog/category-precedence.json";
import { StatusShape } from "../backlog/StatusShape";
import { ConfigPage } from "../configuration/ConfigPage";
import { KICKER, SectionHead } from "./SheetParts";

/** The tie-break order the board classifies a card by (JAVA-1628): `CategoryGuide.classifierPrecedence()`, pinned by a test. */
const TIE_BREAK_ORDER = precedence as Category[];

/**
 * Categories, in the workspace's settings (JAVA-519; rebuilt to JAVA-516's design by JAVA-518; JAVA-1628 made it study
 * material): how a card is given its category, then every kind of card in its group, each row leading to the category's
 * sheet, where its contract and who works it live.
 */
export function CategoriesView() {
  const study = useCopy().study;
  return (
    <ConfigPage wide title="Categories" lede="What kind of work a card is. Its category decides what the card must say before work starts, what done means, and who works it.">
      <Text as="p" className="hidden max-w-[62ch] text-sm text-[color:var(--jd-muted)] sm:block">
        Beside each category, how many roles work it in each phase on Officium&apos;s default table. A project can change any cell
        in its Work Profile.
      </Text>
      <section aria-labelledby="categories-order" className="flex flex-col gap-5">
        <SectionHead id="categories-order">{study.categoryOrder.heading}</SectionHead>
        <Text as="p" className="max-w-[62ch] text-base text-[color:var(--jd-muted)]">
          {study.categoryOrder.lede}
        </Text>
        <ol className="flex flex-col gap-2 pl-0">
          {study.categoryOrder.steps.map((step, i) => (
            <li key={step} className="flex flex-row items-start gap-3">
              <Text aria-hidden="true" className="w-5 shrink-0 font-[family-name:var(--font-jd-kicker)] font-bold text-[color:var(--jd-muted)]">{`${i + 1}.`}</Text>
              <Text>{step}</Text>
            </li>
          ))}
        </ol>
        <ol aria-label={study.categoryOrder.heading} className="flex flex-row flex-wrap gap-2">
          {TIE_BREAK_ORDER.map((id, i) => (
            <li key={id}>
              <Link
                href={categorySheetHref(id)}
                className="flex min-h-11 flex-row items-center gap-2 rounded-full border border-[color:var(--jd-line)] px-3 text-sm hover:bg-muted"
              >
                <Text className="font-[family-name:var(--font-jd-kicker)] text-xs font-bold text-[color:var(--jd-muted)]">{`${i + 1}`}</Text>
                <Text>{CATEGORY_CONFIG[id].label}</Text>
              </Link>
            </li>
          ))}
        </ol>
        <Text as="p" className="max-w-[62ch] text-sm text-[color:var(--jd-muted)]">
          {study.categoryOrder.epicNote}
        </Text>
      </section>
      {CATEGORY_GROUPS.map((group) => (
        <section key={group.label} aria-labelledby={`group-${group.categories[0]}`} className="flex flex-col gap-2.5">
          <h2 id={`group-${group.categories[0]}`} className={KICKER}>
            {group.label}
          </h2>
          <ul className="flex flex-col border-t border-[color:var(--jd-line)]">
            {group.categories.map((id) => (
              <li key={id} id={`category-${id}`} className="border-b border-[color:var(--jd-line)]">
                <Link
                  href={categorySheetHref(id)}
                  data-testid="category-entry"
                  data-category={id}
                  className="flex min-h-14 flex-row flex-wrap items-center gap-x-3.5 gap-y-2 px-1 py-2.5 hover:bg-muted"
                >
                  <div className="flex min-w-0 flex-1 basis-56 flex-col gap-1.5">
                    <span aria-hidden="true" className="h-1 w-7 rounded-full" style={{ background: categoryColor(id) }} />
                    <Text className="font-bold">{CATEGORY_CONFIG[id].label}</Text>
                    <Text className="text-sm text-[color:var(--jd-muted)]">{CATEGORY_CONFIG[id].hint}</Text>
                  </div>
                  <MiniTrack id={id} />
                  <Text aria-hidden="true" className="w-6 shrink-0 text-right font-[family-name:var(--font-jd-kicker)] font-bold">
                    →
                  </Text>
                </Link>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </ConfigPage>
  );
}

/** Each phase's polygon over how many roles work the category there (the default matrix): the
 *  sheet says it in words, so here it is decoration. */
function MiniTrack({ id }: { id: Category }) {
  return (
    <div aria-hidden="true" className="hidden shrink-0 flex-row items-end gap-1.5 sm:flex">
      {PHASES.map((phase) => (
        <div key={phase} className="flex w-6 flex-col items-center gap-1">
          <StatusShape status={PHASE_STATUS[phase]} className="size-4" />
          <Text className="font-[family-name:var(--font-jd-kicker)] text-[10px] font-bold text-[color:var(--jd-muted)]">
            {DEFAULT_ROLE_MATRIX.categories[id]?.[phase]?.length ?? 0}
          </Text>
        </div>
      ))}
    </div>
  );
}
